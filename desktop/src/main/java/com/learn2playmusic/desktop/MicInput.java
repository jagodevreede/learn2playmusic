package com.learn2playmusic.desktop;

import be.tarsos.dsp.AudioDispatcher;
import be.tarsos.dsp.AudioEvent;
import be.tarsos.dsp.io.jvm.AudioDispatcherFactory;
import be.tarsos.dsp.pitch.PitchProcessor;
import be.tarsos.dsp.pitch.PitchDetectionHandler;
import be.tarsos.dsp.pitch.PitchDetectionResult;

import javax.sound.sampled.LineUnavailableException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Captures microphone audio and detects pitch for saxophone.
 * <p>
 * This class uses TarsosDSP for low-latency audio capture and pitch detection.
 * It provides a callback mechanism for when a note is detected.
 */
public class MicInput {

    private AudioDispatcher dispatcher;
    private PitchProcessor pitchProcessor;
    private final List<PitchListener> listeners = new ArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);

    /** Callback interface for when pitch is detected */
    public interface PitchListener {
        /** Called when a note is detected */
        void onPitchDetected(double frequencyHz, double confidence, long timestampMs);

        /** Called when audio is silent for a period */
        void onSilence();
    }

    /** Start microphone capture */
    public void start() {
        if (running.get()) return;

        try {
            // Create dispatcher with default microphone
            dispatcher = AudioDispatcherFactory.fromDefaultMicrophone(44100, 1024);

            // Create pitch processor (YIN algorithm) with callback
            pitchProcessor = new PitchProcessor(PitchProcessor.PitchEstimationAlgorithm.YIN,
                    44100, 1024, new PitchDetectionHandler() {
                @Override
                public void handlePitch(PitchDetectionResult pitchDetectionResult, AudioEvent audioEvent) {
                    double frequency = (double) pitchDetectionResult.getPitch();
                    double confidence = (double) pitchDetectionResult.getProbability();
                    long timestamp = System.currentTimeMillis();

                    // TODO: expose audio RMS / level to the UI so the HUD meter
                    //       can show a real signal instead of a static one.

                    // Notify all listeners
                    for (PitchListener listener : listeners) {
                        listener.onPitchDetected(frequency, confidence, timestamp);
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

    /** Stop microphone capture */
    public void stop() {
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
}
