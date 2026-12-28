package com.learn2playmusic.desktop.audio;

import com.learn2playmusic.desktop.playback.PlaybackClock;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

/**
 * Low-latency metronome click generator using Java Sound's SourceDataLine.
 * <p>
 * Supports multiple sound variants (click, kick drum, rimshot, woodblock, cowbell)
 * and fires a {@link BeatListener} on every beat so the UI can sync playback
 * (note stepping, cursor movement, highlighting) to the metronome.
 */
public class Metronome {

    /** Sound variants available for the metronome. */
    public enum Sound {
        CLICK,       // Short high-pitched sine burst (classic metronome click)
        KICK,        // Low-frequency sine sweep (thump)
        RIMSHOT,     // White-noise burst + high click
        WOODBLOCK,   // Short high sine with fast decay ("thock")
        COWBELL,     // Dual-frequency metallic ring
        NONE         // Silent – keeps firing beat events but makes no sound
    }

    private static final int SAMPLE_RATE = 44100;
    private static final int CLICK_DURATION_MS = 60;
    private static final int KICK_DURATION_MS = 140;

    private final double bpm;
    private volatile byte[] normalBuffer;  // standard beat
    private volatile byte[] accentBuffer;  // downbeat (beat 1 of each measure)
    private volatile byte[] kickBuffer;     // count-in beats, never silent
    private volatile byte[] kickAccentBuffer;
    private final int countInBeats;
    private final PlaybackClock clock;
    /** When false, normal beats are silent but beat events and the count-in keep going. */
    private volatile boolean clickEnabled = true;
    private SourceDataLine line;
    private ScheduledExecutorService scheduler;
    private final AtomicInteger beatCount = new AtomicInteger(0);
    private volatile boolean running = false;
    private volatile boolean immediateFirstBeat = false;
    private BeatListener beatListener;

    /** Callback fired on every metronome beat. */
    public interface BeatListener {
        void onBeat(int beatNumber);
    }

    /**
     * @param countInBeats number of leading beats played as a kick (audible even
     *                     when the selected sound is NONE)
     * @param clock        shared timing reference stamped on beat 1, or null
     */
    public Metronome(double bpm, Sound sound, int countInBeats, PlaybackClock clock) {
        this.bpm = bpm;
        this.countInBeats = Math.max(0, countInBeats);
        this.clock = clock;
        this.normalBuffer = buildBuffer(sound, CLICK_DURATION_MS, false);
        this.accentBuffer = buildBuffer(sound, Math.max(CLICK_DURATION_MS + 40, KICK_DURATION_MS), true);
        this.kickBuffer = buildBuffer(Sound.KICK, CLICK_DURATION_MS, false);
        this.kickAccentBuffer = buildBuffer(Sound.KICK,
                Math.max(CLICK_DURATION_MS + 40, KICK_DURATION_MS), true);
    }

    /** Build a PCM mono 16-bit buffer for the given sound variant. */
    private byte[] buildBuffer(Sound sound, int durationMs, boolean accent) {
        int samples = (int) Math.round(SAMPLE_RATE * durationMs / 1000.0);
        byte[] pcm = new byte[samples * 2];
        int pcmIndex = 0;

        Random rng = new Random(42); // deterministic noise
        double volume = accent ? 0.45 : 0.30;

        for (int i = 0; i < samples; i++) {
            double t = i / (double) SAMPLE_RATE;
            double sample = 0.0;

            switch (sound) {
                case KICK -> {
                    // Sine sweep from high to low pitch with fast decay.
                    double freqStart = accent ? 180.0 : 120.0;
                    double freqEnd   = accent ? 60.0  : 40.0;
                    double freq = freqStart * Math.pow(freqEnd / freqStart, t / (durationMs / 1000.0));
                    double phase = 2 * Math.PI * freqStart * (durationMs / 1000.0) *
                            (1 - Math.pow(freqEnd / freqStart, t / (durationMs / 1000.0))) /
                            Math.log(freqEnd / freqStart);
                    double envelope = Math.exp(-t * 22.0) * (1.0 - Math.exp(-t * 200.0));
                    sample = volume * envelope * Math.sin(phase);
                }
                case RIMSHOT -> {
                    double noise = rng.nextDouble() * 2.0 - 1.0;
                    double envelope = Math.exp(-t * 180.0);
                    double click = volume * Math.exp(-t * 400.0) * Math.sin(2 * Math.PI * 2500.0 * t);
                    sample = 0.18 * noise * envelope + click;
                }
                case WOODBLOCK -> {
                    double freq = 900.0 * (1.0 - 0.15 * t / (durationMs / 1000.0));
                    double envelope = Math.exp(-t * 300.0) * (1.0 - Math.exp(-t * 300.0));
                    sample = volume * envelope * Math.sin(2 * Math.PI * freq * t);
                }
                case COWBELL -> {
                    double f1 = 660.0;
                    double f2 = 990.0;
                    double envelope = Math.exp(-t * 120.0) * (1.0 - Math.exp(-t * 150.0));
                    sample = volume * envelope *
                            (0.6 * Math.sin(2 * Math.PI * f1 * t) + 0.4 * Math.sin(2 * Math.PI * f2 * t));
                }
                case CLICK -> {
                    double freq = accent ? 1200.0 : 1000.0;
                    double envelope = Math.exp(-t * 20.0) * (1.0 - Math.exp(-t * 150.0));
                    sample = volume * envelope * Math.sin(2 * Math.PI * freq * t);
                }
                case NONE -> {
                    // Silent – no audio output, but the beat still fires.
                    sample = 0.0;
                }
            }

            if (sample > 1.0) sample = 1.0;
            if (sample < -1.0) sample = -1.0;
            short s = (short) (sample * Short.MAX_VALUE);
            pcm[pcmIndex++] = (byte) (s & 0xFF);
            pcm[pcmIndex++] = (byte) ((s >> 8) & 0xFF);
        }
        return pcm;
    }

    public void start() {
        if (running) return;
        running = true;
        beatCount.set(0);
        SourceDataLine openedLine = null;

        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            openedLine = (SourceDataLine) AudioSystem.getLine(info);
            if (openedLine == null) {
                throw new IllegalStateException("Could not open SourceDataLine for metronome.");
            }
            openedLine.open(format);
            openedLine.start();
            this.line = openedLine;

            long periodMs = Math.round(60000.0 / bpm);
            if (clock != null) {
                clock.setBeatPeriodMs(periodMs);
            }
            scheduler = Executors.newSingleThreadScheduledExecutor(schedulerThreadFactory());
            scheduler.scheduleAtFixedRate(() -> {
                if (running) {
                    int beat = beatCount.incrementAndGet();
                    long nowNs = System.nanoTime();
                    if (clock != null && beat == 1) {
                        clock.markBeatOneIfUnset(nowNs);
                    }
                    writeClick(beat);
                    if (beatListener != null) {
                        beatListener.onBeat(beat);
                    }
                }
            }, immediateFirstBeat ? 0 : periodMs, periodMs, TimeUnit.MILLISECONDS);

        } catch (Exception e) {
            running = false;
            if (openedLine != null) {
                try {
                    openedLine.stop();
                } catch (Exception ignored) {}
                openedLine.close();
            }
            this.line = null;
            if (scheduler != null) {
                scheduler.shutdownNow();
                scheduler = null;
            }
            throw new RuntimeException("Failed to start metronome", e);
        }
    }

    private void writeClick(int beatNumber) {
        if (!running || line == null) return;
        byte[] buffer;
        if (beatNumber <= countInBeats) {
            // Count-in is always audible, even when the play click is muted.
            buffer = (beatNumber % 4 == 1) ? kickAccentBuffer : kickBuffer;
        } else if (!clickEnabled) {
            return;
        } else {
            buffer = (beatNumber % 4 == 1) ? accentBuffer : normalBuffer;
        }
        line.write(buffer, 0, buffer.length);
    }

    public void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        if (line != null) {
            try {
                line.drain();
            } catch (Exception ignored) {}
            line.stop();
            line.close();
            line = null;
        }
    }

    /**
     * Daemon scheduler thread: stopping the metronome is still the caller's
     * job, but a stray click track must never keep the JVM alive after the
     * window closes.
     */
    static ThreadFactory schedulerThreadFactory() {
        return runnable -> {
            Thread thread = new Thread(runnable, "metronome");
            thread.setDaemon(true);
            return thread;
        };
    }

    public void setBeatListener(BeatListener listener) {
        this.beatListener = listener;
    }

    /** Mute/unmute normal beats live; beat events and count-in clicks are unaffected. */
    public void setClickEnabled(boolean enabled) {
        this.clickEnabled = enabled;
    }

    /** Swap the normal and accent click sound live for the next beat. */
    public void setSound(Sound sound) {
        if (sound == null) return;
        this.normalBuffer = buildBuffer(sound, CLICK_DURATION_MS, false);
        this.accentBuffer = buildBuffer(sound,
                Math.max(CLICK_DURATION_MS + 40, KICK_DURATION_MS), true);
    }

    /**
     * Fire beat 1 as soon as {@link #start()} is called instead of after one
     * period. Used when a run is triggered by a note the player already played:
     * the click, cursor and clock must all begin at that onset.
     */
    public void setImmediateFirstBeat(boolean immediate) {
        this.immediateFirstBeat = immediate;
    }

    public boolean isRunning() {
        return running;
    }
}
