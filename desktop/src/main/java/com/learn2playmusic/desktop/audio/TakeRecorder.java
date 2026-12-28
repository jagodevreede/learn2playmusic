package com.learn2playmusic.desktop.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stages a scored run's microphone audio into a private temporary WAV. There is
 * no recording UI and no saved take: the summary's Export button encodes the
 * staged WAV to MP3 on demand, and the WAV is deleted when the summary closes
 * (or when a run is cancelled without opening a summary).
 */
public final class TakeRecorder {

    private final MicInput mic;
    private Path activeWav;
    private long startedNs;
    private long trimLeadNs;

    public TakeRecorder(MicInput mic) {
        if (mic == null) throw new IllegalArgumentException("Mic is required");
        this.mic = mic;
    }

    /** Start staging the current run's raw microphone audio. */
    public synchronized void startTake() throws IOException {
        if (activeWav != null) throw new IllegalStateException("A run is already being staged");
        Path wav = Files.createTempFile("learn2playmusic-run-", ".wav");
        try {
            mic.startRecording(wav);
        } catch (RuntimeException ex) {
            try {
                Files.deleteIfExists(wav);
            } catch (IOException ignored) {
                // Best-effort cleanup of the temp file.
            }
            throw ex;
        }
        activeWav = wav;
        startedNs = System.nanoTime();
        trimLeadNs = 0;
    }

    /** Monotonic time at which the current run started being staged. */
    public synchronized long getStartedNs() {
        return startedNs;
    }

    /**
     * Drop leading silence before encoding. The caller already subtracts a
     * small pre-roll so the triggering note's attack is preserved.
     */
    public synchronized void setTrimLeadNs(long trimLeadNs) {
        if (activeWav != null) this.trimLeadNs = Math.max(0L, trimLeadNs);
    }

    /** Discard the staged audio (cancelled armed run, navigation). */
    public synchronized void cancelTake() {
        if (activeWav == null) return;
        Path wav = mic.stopRecording();
        if (wav == null) wav = activeWav;
        activeWav = null;
        trimLeadNs = 0;
        try {
            Files.deleteIfExists(wav);
        } catch (IOException ignored) {
            // A leftover temp WAV is harmless.
        }
    }

    /**
     * Stop staging and retain the temporary WAV for the summary's Export
     * button (completed or manually stopped run). The caller owns the returned
     * file and must delete it.
     */
    public synchronized Take stopTake() {
        if (activeWav == null) return null;
        Path expected = activeWav;
        activeWav = null;
        Path recorded = mic.stopRecording();
        if (recorded == null) recorded = expected;
        long trim = trimLeadNs;
        trimLeadNs = 0;
        return new Take(recorded, trim);
    }

    public synchronized boolean isRecording() {
        return activeWav != null;
    }

    /** A completed run's temporary WAV; delete it once the summary is closed. */
    public static final class Take {
        private final Path wav;
        private final long trimLeadNs;
        private boolean deleted;

        Take(Path wav, long trimLeadNs) {
            this.wav = wav;
            this.trimLeadNs = trimLeadNs;
        }

        public Path wav() { return wav; }
        public long trimLeadNs() { return trimLeadNs; }

        /** Delete the temporary WAV; safe to call more than once. */
        public synchronized void delete() {
            if (deleted) return;
            deleted = true;
            try {
                Files.deleteIfExists(wav);
            } catch (IOException ignored) {
                // Best-effort cleanup of the temp file.
            }
        }
    }
}
