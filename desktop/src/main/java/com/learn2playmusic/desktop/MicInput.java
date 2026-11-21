package com.learn2playmusic.desktop;

import be.tarsos.dsp.AudioDispatcher;
import be.tarsos.dsp.AudioEvent;
import be.tarsos.dsp.AudioProcessor;
import be.tarsos.dsp.io.jvm.AudioDispatcherFactory;
import be.tarsos.dsp.io.jvm.WaveformWriter;
import be.tarsos.dsp.pitch.PitchProcessor;
import be.tarsos.dsp.pitch.PitchDetectionHandler;
import be.tarsos.dsp.pitch.PitchDetectionResult;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.LineUnavailableException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Captures microphone audio and detects pitch for saxophone.
 * <p>
 * This class uses TarsosDSP for low-latency audio capture and pitch detection.
 * It provides a callback mechanism for when a note is detected, and emits a
 * silence event after a short run of unpitched frames so listeners can reset
 * their note/silence state.
 */
public class MicInput {

    /** Consecutive unpitched frames before {@link PitchListener#onSilence()} fires. */
    private static final int SILENCE_FRAMES = 5;

    private AudioDispatcher dispatcher;
    private PitchProcessor pitchProcessor;
    private RecordingProcessor recorder;
    private final List<PitchListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile int unpitchedFrames = 0;
    private volatile boolean silenceNotified = true;

    /** Callback interface for when pitch is detected */
    public interface PitchListener {
        /**
         * Called when a note is detected.
         *
         * @param timestampNs monotonic timestamp from {@link System#nanoTime()},
         *                    directly comparable with {@link PlaybackClock}
         */
        void onPitchDetected(double frequencyHz, double confidence, long timestampNs);

        /** Called when audio is silent for a period (no pitched frames). */
        void onSilence();
    }

    /** Start microphone capture */
    public void start() {
        if (running.get()) return;
        unpitchedFrames = 0;
        silenceNotified = true;

        try {
            // Create dispatcher with default microphone
            dispatcher = AudioDispatcherFactory.fromDefaultMicrophone(44100, 1024);

            // Create pitch processor (YIN algorithm) with callback
            pitchProcessor = new PitchProcessor(PitchProcessor.PitchEstimationAlgorithm.YIN,
                    44100, 1024, new PitchDetectionHandler() {
                @Override
                public void handlePitch(PitchDetectionResult pitchDetectionResult, AudioEvent audioEvent) {
                    float pitch = pitchDetectionResult.getPitch();
                    boolean pitched = pitchDetectionResult.isPitched() && pitch > 0;

                    if (pitched) {
                        unpitchedFrames = 0;
                        silenceNotified = false;
                        long timestampNs = System.nanoTime();
                        for (PitchListener listener : listeners) {
                            listener.onPitchDetected(pitch,
                                    pitchDetectionResult.getProbability(), timestampNs);
                        }
                    } else if (++unpitchedFrames >= SILENCE_FRAMES && !silenceNotified) {
                        silenceNotified = true;
                        for (PitchListener listener : listeners) {
                            listener.onSilence();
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
        // Matches AudioDispatcherFactory.fromDefaultMicrophone(44100, 1024).
        AudioFormat format = new AudioFormat(44100.0f, 16, 1, true, false);
        recorder = new RecordingProcessor(wavFile, new WaveformWriter(format, wavFile.toString()));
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

    /** Remove a listener */
    public void removeListener(PitchListener listener) {
        listeners.remove(listener);
    }

    /** Check if mic is currently running */
    public boolean isRunning() {
        return running.get();
    }

    /** Serializes a buffer write with the finalization done on stop. */
    private static final class RecordingProcessor implements AudioProcessor {
        private final Path wavFile;
        private final WaveformWriter writer;

        RecordingProcessor(Path wavFile, WaveformWriter writer) {
            this.wavFile = wavFile;
            this.writer = writer;
        }

        @Override
        public synchronized boolean process(AudioEvent audioEvent) {
            return writer.process(audioEvent);
        }

        @Override
        public synchronized void processingFinished() {
            writer.processingFinished();
        }
    }
}
