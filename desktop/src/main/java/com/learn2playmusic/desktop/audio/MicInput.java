package com.learn2playmusic.desktop.audio;

import be.tarsos.dsp.AudioDispatcher;
import be.tarsos.dsp.AudioEvent;
import be.tarsos.dsp.AudioProcessor;
import be.tarsos.dsp.io.jvm.AudioDispatcherFactory;
import be.tarsos.dsp.pitch.PitchDetectionHandler;
import be.tarsos.dsp.pitch.PitchDetectionResult;
import be.tarsos.dsp.pitch.PitchProcessor;
import com.learn2playmusic.core.music.PitchMath;
import com.learn2playmusic.desktop.playback.PlaybackClock;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;

/**
 * Captures microphone audio and detects pitch for saxophone.
 * <p>
 * This class uses TarsosDSP for low-latency audio capture and pitch detection.
 * Pitches are range-filtered for the selected instrument, must be at or above
 * the configurable post-gain note-level cutoff, and must remain stable for the
 * configured note-start time (default 50 ms, range 20-250 ms) before listeners
 * receive them. A short run of unpitched or below-cutoff frames emits a silence
 * event so listeners can reset their note/silence state.
 */
public class MicInput {

    /**
     * Consecutive unpitched frames before {@link PitchListener#onSilence()} fires.
     * At the 1024-sample hop with 44.1 kHz audio that is ~70 ms.
     */
    private static final int SILENCE_FRAMES = 3;

    static final int SAMPLE_RATE = 44100;
    /**
     * Dispatcher/YIN buffer; the two must match or YIN sees only a slice of each event.
     * TarsosDSP's YIN only uses half the buffer as its lag range, so 1024 capped
     * detection at ~86 Hz and missed/clamped the baritone's lowest written notes
     * (A3-F4 sound ~65-92 Hz). 2048/1024 lowers the floor to ~43 Hz with a
     * ~23 ms frame hop, keeping the entire instrument range detectable.
     */
    static final int BUFFER_SIZE = 2048;
    static final int OVERLAP = 1024;
    /** Raw mic samples at/above this magnitude are clipped at the ADC. */
    static final float CLIP_THRESHOLD = 0.999f;

    private AudioDispatcher dispatcher;
    private RecordingProcessor recorder;
    private final GainLevelProcessor gainProcessor = new GainLevelProcessor(this::handleLevel);
    private final List<PitchListener> listeners = new CopyOnWriteArrayList<>();
    private final List<LevelListener> levelListeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final PitchDurationGate pitchDurationGate = new PitchDurationGate();
    /** Shared input range selected in the tuner; read on the audio thread. */
    private volatile TransposingInstrument selectedInstrument = TransposingInstrument.DEFAULT;
    /** Minimum post-gain peak level (dBFS) for a pitch frame to count as a note. */
    private volatile double noteCutoffDbfs = SessionSettings.NOTE_CUTOFF_DEFAULT_DB;
    /** Minimum stable pitch duration (ms) before a note counts. */
    private volatile int noteStartMs = SessionSettings.NOTE_START_DEFAULT_MS;
    /** Latest post-gain peak level from the event currently being processed. */
    private volatile double currentPeakDbfs = -96.0;

    private volatile int unpitchedFrames = 0;
    private volatile boolean silenceNotified = true;
    private volatile long lastPitchedTimestampNs = 0;

    /** Callback interface for when pitch is detected */
    public interface PitchListener {
        /**
         * Called after a pitch has remained stable for the configured note-start
         * duration. The timestamp marks the first frame of that pitch, not when
         * it was released.
         *
         * @param timestampNs monotonic timestamp from {@link System#nanoTime()},
         *                    directly comparable with {@link PlaybackClock}
         */
        void onPitchDetected(double frequencyHz, double confidence, long timestampNs);

        /**
         * Called once when a sounding pitch ends (release, unpitched frames, or
         * falling below the level cutoff). {@code timestampNs} is the timestamp
         * of the last pitched frame, in the same monotonic base as
         * {@link #onPitchDetected}.
         */
        default void onPitchReleased(long timestampNs) { }

        /** Called when audio is silent for a period (no pitched frames). */
        void onSilence();
    }

    /** One input-level reading, taken after the software gain has been applied. */
    public record Level(double peakDbfs, boolean inputClipping) {
    }

    /** Callback for live input levels (the tuner gauge); called on the mic thread. */
    @FunctionalInterface
    public interface LevelListener {
        void onLevel(Level level);
    }

    /** Holds a new pitch until it has remained stable for the minimum duration. */
    static final class PitchDurationGate {
        private static final double STABILITY_TOLERANCE_CENTS = 50.0;
        private static final long MAX_CANDIDATE_GAP_NS = 100_000_000L;

        record PitchSample(double frequencyHz, double confidence, long timestampNs) { }

        private volatile long minDurationNs =
                SessionSettings.NOTE_START_DEFAULT_MS * 1_000_000L;
        private final List<PitchSample> candidate = new ArrayList<>();
        private long startNs;
        private long lastNs;
        private double anchorHz;
        private boolean qualified;

        /** Empty until qualified; then releases held frames once and streams subsequent ones. */
        List<PitchSample> accept(double frequencyHz, double confidence, long timestampNs) {
            boolean candidateLive = anchorHz > 0
                    && timestampNs >= startNs
                    && timestampNs - lastNs <= MAX_CANDIDATE_GAP_NS;
            if (!candidateLive
                    || Math.abs(PitchMath.centsBetween(frequencyHz, anchorHz))
                            > STABILITY_TOLERANCE_CENTS) {
                startCandidate(frequencyHz, confidence, timestampNs);
                return List.of();
            }

            lastNs = timestampNs;
            PitchSample sample = new PitchSample(frequencyHz, confidence, timestampNs);
            if (qualified) {
                return List.of(sample);
            }

            candidate.add(sample);
            if (timestampNs - startNs < minDurationNs) {
                return List.of();
            }

            qualified = true;
            List<PitchSample> released = List.copyOf(candidate);
            candidate.clear();
            return released;
        }

        /** Drop an unfinished burst on any unpitched frame; preserve an accepted pitch briefly. */
        void onUnpitchedFrame() {
            if (!qualified) reset();
        }

        void reset() {
            candidate.clear();
            startNs = 0;
            lastNs = 0;
            anchorHz = 0;
            qualified = false;
        }

        /** Change the minimum stable-pitch duration for subsequent frames. */
        void setMinDurationMs(int durationMs) {
            minDurationNs = SessionSettings.clampNoteStartMs(durationMs) * 1_000_000L;
        }

        private void startCandidate(double frequencyHz, double confidence, long timestampNs) {
            reset();
            anchorHz = frequencyHz;
            startNs = timestampNs;
            lastNs = timestampNs;
            candidate.add(new PitchSample(frequencyHz, confidence, timestampNs));
        }
    }

    /** Start microphone capture */
    public void start() {
        if (running.get()) return;
        unpitchedFrames = 0;
        silenceNotified = true;
        lastPitchedTimestampNs = 0;
        currentPeakDbfs = -96.0;
        pitchDurationGate.reset();

        try {
            // Three-arg overload is (sampleRate, bufferSize, overlap). The
            // two-arg overload is (bufferSize, overlap), so passing
            // (44100, 1024) there made 1-second events whose first 512
            // samples were the only ones YIN ever saw.
            dispatcher = AudioDispatcherFactory.fromDefaultMicrophone(
                    SAMPLE_RATE, BUFFER_SIZE, OVERLAP);

            // Gain/level first, so pitch detection and any recording both
            // see the dialled-in signal.
            dispatcher.addAudioProcessor(gainProcessor);

            // Create pitch processor (YIN algorithm) with callback
            PitchProcessor pitchProcessor = new PitchProcessor(PitchProcessor.PitchEstimationAlgorithm.YIN,
                    SAMPLE_RATE, BUFFER_SIZE, new PitchDetectionHandler() {
                @Override
                public void handlePitch(PitchDetectionResult pitchDetectionResult, AudioEvent audioEvent) {
                    boolean pitched = acceptsPitch(pitchDetectionResult, currentPeakDbfs);

                    if (pitched) {
                        float pitch = pitchDetectionResult.getPitch();
                        unpitchedFrames = 0;
                        long timestampNs = System.nanoTime();
                        List<PitchDurationGate.PitchSample> released = pitchDurationGate.accept(
                                pitch, pitchDetectionResult.getProbability(), timestampNs);
                        if (!released.isEmpty()) {
                            silenceNotified = false;
                            for (PitchDurationGate.PitchSample sample : released) {
                                lastPitchedTimestampNs = sample.timestampNs();
                                for (PitchListener listener : listeners) {
                                    listener.onPitchDetected(sample.frequencyHz(),
                                            sample.confidence(), sample.timestampNs());
                                }
                            }
                        }
                    } else {
                        pitchDurationGate.onUnpitchedFrame();
                        if (++unpitchedFrames >= SILENCE_FRAMES && !silenceNotified) {
                            silenceNotified = true;
                            long releaseNs = lastPitchedTimestampNs;
                            pitchDurationGate.reset();
                            for (PitchListener listener : listeners) {
                                listener.onPitchReleased(releaseNs);
                            }
                            for (PitchListener listener : listeners) {
                                listener.onSilence();
                            }
                        }
                    }
                }
            });

            // Register processor with dispatcher
            dispatcher.addAudioProcessor(pitchProcessor);

            // AudioDispatcher is a Runnable; run it on a dedicated daemon thread
            Thread audioThread = new Thread(dispatcher, "mic-input");
            audioThread.setDaemon(true);
            audioThread.start();

            running.set(true);
            System.out.println("MicInput started for pitch detection");
        } catch (LineUnavailableException e) {
            throw new RuntimeException("Audio device unavailable: " + e.getMessage(), e);
        }
    }

    /**
     * Start writing the incoming mic buffers to a WAV file. The mic must already
     * be running; the writer is attached to the same dispatcher as the pitch
     * detector so both see the identical audio stream.
     */
    public synchronized void startRecording(Path wavFile) {
        if (!running.get() || dispatcher == null) {
            throw new IllegalStateException("Start the mic before recording");
        }
        if (recorder != null) {
            throw new IllegalStateException("A recording is already in progress");
        }
        try {
            recorder = new RecordingProcessor(wavFile);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not stage recording to " + wavFile, ex);
        }
        dispatcher.addAudioProcessor(recorder);
    }

    /**
     * Finish the current WAV recording. Removing the processor from the
     * dispatcher also calls {@code processingFinished()}, which writes the WAV
     * header; the call is synchronized so no buffer can be written afterwards.
     *
     * @return the WAV file, or {@code null} if nothing was being recorded
     */
    public synchronized Path stopRecording() {
        if (recorder == null) return null;
        RecordingProcessor finished = recorder;
        recorder = null;
        dispatcher.removeAudioProcessor(finished);
        return finished.wavFile;
    }

    /** True while a take is being captured. */
    public synchronized boolean isRecording() {
        return recorder != null;
    }

    /** Stop microphone capture, finishing any active take first. */
    public void stop() {
        stopRecording();
        if (running.compareAndSet(true, false)) {
            try {
                dispatcher.stop();
                System.out.println("MicInput stopped");
            } catch (Exception e) {
                System.err.println("Error stopping MicInput: " + e.getMessage());
            }
        }
    }

    /** Add a listener for pitch events */
    public void addListener(PitchListener listener) {
        listeners.add(listener);
    }

    /** Add a listener for live input levels (called on the mic thread). */
    public void addLevelListener(LevelListener listener) {
        levelListeners.add(listener);
    }

    private void notifyLevel(Level level) {
        for (LevelListener listener : levelListeners) {
            listener.onLevel(level);
        }
    }

    /** Track the latest gained peak before the YIN callback runs for the same event. */
    private void handleLevel(Level level) {
        currentPeakDbfs = level.peakDbfs();
        notifyLevel(level);
    }

    /**
     * Whether a YIN frame is a usable note detection: pitched, within the
     * selected instrument's range and at/above the configured note cutoff.
     */
    boolean acceptsPitch(PitchDetectionResult pitchDetectionResult, double peakDbfs) {
        if (pitchDetectionResult == null || !pitchDetectionResult.isPitched()) return false;
        float pitch = pitchDetectionResult.getPitch();
        return pitch > 0
                && peakDbfs >= noteCutoffDbfs
                && selectedInstrument.canPlaySoundingFrequency(pitch);
    }

    /** Set the minimum post-gain peak level (dBFS) required for pitch detections. */
    public void setNoteCutoffDb(double cutoffDb) {
        noteCutoffDbfs = SessionSettings.clampNoteCutoffDb(cutoffDb);
    }

    /** Current minimum post-gain peak level (dBFS) required for pitch detections. */
    public double getNoteCutoffDb() {
        return noteCutoffDbfs;
    }

    /**
     * Set how long (ms) a pitch must stay stable before it counts as a note,
     * clamped to 20-250 ms (default 50 ms).
     */
    public void setNoteStartMs(int startMs) {
        noteStartMs = SessionSettings.clampNoteStartMs(startMs);
        pitchDurationGate.setMinDurationMs(noteStartMs);
    }

    /** Current minimum stable-pitch duration (ms) before a note counts. */
    public int getNoteStartMs() {
        return noteStartMs;
    }

    /**
     * Set the software input gain in decibels, clamped to
     * {@link SessionSettings#MIC_GAIN_MIN_DB}..{@link SessionSettings#MIC_GAIN_MAX_DB}.
     * Applied to the float samples before pitch detection and recording.
     * Note this cannot undo clipping that already happened at the mic/ADC:
     * {@link Level#inputClipping()} reports that separately.
     */
    public void setGainDb(double gainDb) {
        gainProcessor.setGainDb(gainDb);
    }

    /**
     * Set the instrument whose playable range gates pitch callbacks for all
     * listeners. The raw audio stream and recordings remain unchanged.
     */
    public void setSelectedInstrument(TransposingInstrument instrument) {
        if (instrument != null) {
            selectedInstrument = instrument;
        }
    }

    static double clampGainDb(double gainDb) {
        return Math.max(SessionSettings.MIC_GAIN_MIN_DB,
                Math.min(SessionSettings.MIC_GAIN_MAX_DB, gainDb));
    }

    static double gainDbToLinear(double gainDb) {
        return Math.pow(10.0, clampGainDb(gainDb) / 20.0);
    }

    /** Peak level in dBFS; silence floors at -96 dB instead of -infinity. */
    static double linearToDbfs(double linear) {
        if (linear <= 0.0) return -96.0;
        return Math.max(-96.0, 20.0 * Math.log10(linear));
    }

    /** Remove a listener */
    public void removeListener(PitchListener listener) {
        listeners.remove(listener);
    }

    /** Check if mic is currently running */
    public boolean isRunning() {
        return running.get();
    }

    /**
     * Applies the software gain in place and reports the resulting peak
     * level (plus whether the raw input was already clipping). Must sit
     * first in the chain so pitch detection and the recorder both see the
     * gained samples.
     */
    static final class GainLevelProcessor implements AudioProcessor {
        private final Consumer<Level> levelConsumer;
        private volatile double gainLinear = 1.0;

        GainLevelProcessor(Consumer<Level> levelConsumer) {
            this.levelConsumer = levelConsumer;
        }

        void setGainDb(double gainDb) {
            gainLinear = gainDbToLinear(gainDb);
        }

        @Override
        public boolean process(AudioEvent audioEvent) {
            float[] buffer = audioEvent.getFloatBuffer();
            if (buffer == null || buffer.length == 0) return true;
            // The dispatcher slides the buffer by (length - overlap) each
            // event, so the head samples were already gained when they were
            // new in the previous event. Gaining the whole buffer would
            // apply the gain twice there and put an amplitude step in the
            // middle of YIN's window. Only the new samples are gained (and
            // measured) here, mirroring RecordingProcessor.
            int from = Math.min(audioEvent.getOverlap(), buffer.length);
            double gain = gainLinear;
            double rawPeak = 0.0;
            double gainedPeak = 0.0;
            for (int i = from; i < buffer.length; i++) {
                rawPeak = Math.max(rawPeak, Math.abs(buffer[i]));
                buffer[i] *= gain;
                gainedPeak = Math.max(gainedPeak, Math.abs(buffer[i]));
            }
            levelConsumer.accept(new Level(linearToDbfs(gainedPeak), rawPeak >= CLIP_THRESHOLD));
            return true;
        }

        @Override
        public void processingFinished() {
        }
    }

    /**
     * Writes the (already gained) float samples as 16-bit little-endian PCM
     * WAV. This deliberately does not use TarsosDSP's WaveformWriter: that
     * writes the dispatcher's raw line bytes, which are big-endian, under
     * whatever header format it is given -- declaring little-endian there
     * byte-swapped every sample and turned takes into full-level noise.
     * Converting from the float buffer avoids any byte-order assumptions.
     * Serializes buffer writes with the finalization done on stop.
     */
    static final class RecordingProcessor implements AudioProcessor {
        private final Path wavFile;
        private final Path rawFile;
        private OutputStream rawOut;
        private boolean finished;

        RecordingProcessor(Path wavFile) throws IOException {
            this.wavFile = wavFile;
            this.rawFile = Files.createTempFile("learn2playmusic-take-", ".raw");
            this.rawOut = Files.newOutputStream(rawFile);
        }

        @Override
        public synchronized boolean process(AudioEvent audioEvent) {
            if (finished) return false;
            float[] buffer = audioEvent.getFloatBuffer();
            if (buffer == null) return true;
            // Consecutive events overlap; skip the repeated head samples.
            int from = Math.min(audioEvent.getOverlap(), buffer.length);
            byte[] pcm = new byte[(buffer.length - from) * 2];
            for (int i = from; i < buffer.length; i++) {
                int sample = Math.max(-32768, Math.min(32767,
                        Math.round(buffer[i] * 32767f)));
                int at = (i - from) * 2;
                pcm[at] = (byte) sample;
                pcm[at + 1] = (byte) (sample >> 8);
            }
            try {
                rawOut.write(pcm);
            } catch (IOException ex) {
                System.err.println("Could not write recording staging file: " + ex.getMessage());
            }
            return true;
        }

        @Override
        public synchronized void processingFinished() {
            if (finished) return;
            finished = true;
            try {
                rawOut.close();
                long frames = Files.size(rawFile) / 2;
                try (InputStream in = Files.newInputStream(rawFile);
                     OutputStream out = Files.newOutputStream(wavFile)) {
                    AudioSystem.write(new AudioInputStream(in, Mp3Converter.PCM_FORMAT, frames),
                            AudioFileFormat.Type.WAVE, out);
                }
            } catch (IOException ex) {
                System.err.println("Could not finalize recording " + wavFile + ": " + ex.getMessage());
            } finally {
                try {
                    Files.deleteIfExists(rawFile);
                } catch (IOException ignored) {
                    // A leftover temp file is harmless.
                }
            }
        }
    }
}
