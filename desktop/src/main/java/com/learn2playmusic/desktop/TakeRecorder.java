package com.learn2playmusic.desktop;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Records one MP3 per play-through run. Samples are streamed from the shared
 * mic dispatcher into a temporary WAV; on Stop the WAV is encoded to MP3 in the
 * background and written to the session folder as {@code <base>-N.mp3}, or
 * {@code <base>-N-score-P.mp3} when the run's score points are supplied.
 *
 * <p>The take number starts at 1 and increments for every run, also taking
 * files from earlier sessions into account so existing takes are never
 * overwritten.
 */
public final class TakeRecorder {

    private final MicInput mic;
    private final Path outputDir;
    private final String baseName;
    private final Pattern takePattern;
    private final ExecutorService encoder = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "take-encoder");
        t.setDaemon(true);
        return t;
    });

    private int lastTakeNumber;
    private Path activeWav;
    private String activeFileName;
    private long startedNs;
    private long trimLeadNs;
    private Future<?> lastEncoding;
    private int savedCount;

    public TakeRecorder(MicInput mic, Path outputDir, String scoreTitle) throws IOException {
        this.mic = mic;
        this.outputDir = outputDir.toAbsolutePath().normalize();
        this.baseName = sanitize(scoreTitle);
        this.takePattern = Pattern.compile(
                Pattern.quote(baseName) + "-(\\d+)(?:-score-\\d+)?\\.mp3");
        Files.createDirectories(this.outputDir);
        this.lastTakeNumber = highestExistingTake();
    }

    /** Number that the next take will use (1 when the folder is empty). */
    public synchronized int nextTakeNumber() {
        return lastTakeNumber + 1;
    }

    /** Start capturing a take; returns the MP3 file name it will be saved as. */
    public synchronized String startTake() throws IOException {
        if (activeWav != null) throw new IllegalStateException("A take is already in progress");
        Path wav = Files.createTempFile("learn2playmusic-take-", ".wav");
        try {
            mic.startRecording(wav);
        } catch (RuntimeException ex) {
            Files.deleteIfExists(wav);
            throw ex;
        }
        activeWav = wav;
        activeFileName = baseName + "-" + (++lastTakeNumber) + ".mp3";
        startedNs = System.nanoTime();
        trimLeadNs = 0;
        return activeFileName;
    }

    /** Monotonic time at which the current take was staged. */
    public synchronized long getStartedNs() {
        return startedNs;
    }

    /**
     * Tell the encoder how much leading silence to drop. The caller already
     * subtracted a small pre-roll so the note attack is preserved.
     */
    public synchronized void setTrimLeadNs(long trimLeadNs) {
        this.trimLeadNs = Math.max(0, trimLeadNs);
    }

    /** Discard a take that was armed but never triggered (no MP3 is written). */
    public synchronized void cancelTake() {
        if (activeWav == null) return;
        Path wav = mic.stopRecording();
        activeWav = null;
        activeFileName = null;
        trimLeadNs = 0;
        if (lastTakeNumber > 0) lastTakeNumber--;  // keep take numbers contiguous
        if (wav != null) {
            try {
                Files.deleteIfExists(wav);
            } catch (IOException ignored) {
                // A leftover temp WAV is harmless.
            }
        }
    }

    /**
     * Finish the active take and queue its MP3 conversion.
     *
     * @return the final MP3 path, or {@code null} when no take was active
     */
    public synchronized Path stopTake() {
        return finishTake(null);
    }

    /**
     * Finish the active take, appending the run's score (rounded points, as
     * shown in the UI) to the file name: {@code <base>-N-score-P.mp3}.
     *
     * @return the final MP3 path, or {@code null} when no take was active
     */
    public synchronized Path stopTake(double score) {
        return finishTake(score);
    }

    private Path finishTake(Double score) {
        if (activeWav == null) return null;
        Path wav = mic.stopRecording();
        String finalName = activeFileName;
        if (score != null) {
            long points = Math.max(0, Math.round(score));
            String stem = activeFileName.substring(
                    0, activeFileName.length() - ".mp3".length());
            finalName = stem + "-score-" + points + ".mp3";
        }
        Path target = outputDir.resolve(finalName);
        activeWav = null;
        activeFileName = null;
        long trim = trimLeadNs;
        trimLeadNs = 0;
        savedCount++;
        if (wav == null) return target;
        lastEncoding = encoder.submit(() -> encodeAndClean(wav, target, trim));
        return target;
    }

    public synchronized boolean isRecording() {
        return activeWav != null;
    }

    public Path getOutputDir() {
        return outputDir;
    }

    public synchronized int getSavedCount() {
        return savedCount;
    }

    /** Wait for queued conversions (used on shutdown so no take is truncated). */
    public void awaitIdle() {
        Future<?> pending;
        synchronized (this) {
            pending = lastEncoding;
        }
        if (pending == null) return;
        try {
            pending.get(30, TimeUnit.SECONDS);
        } catch (Exception ex) {
            System.err.println("Timed out finishing recording: " + ex.getMessage());
        }
    }

    private void encodeAndClean(Path wav, Path target, long trimLeadNs) {
        try {
            Mp3Converter.encode(wav, target, trimLeadNs);
            Files.deleteIfExists(wav);
            System.out.println("Saved take to " + target);
        } catch (Exception ex) {
            System.err.println("Could not encode take " + target + ": " + ex.getMessage());
        }
    }

    private int highestExistingTake() {
        int max = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(outputDir, "*.mp3")) {
            for (Path path : files) {
                Matcher m = takePattern.matcher(path.getFileName().toString());
                if (m.matches()) {
                    max = Math.max(max, Integer.parseInt(m.group(1)));
                }
            }
        } catch (IOException | NumberFormatException ex) {
            // A fresh / unreadable folder simply starts at take 1.
        }
        return max;
    }

    /** Turn a score title into a safe file-name stem. */
    public static String sanitize(String title) {
        if (title == null || title.isBlank()) return "recording";
        String cleaned = title.replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        if (cleaned.isEmpty()) return "recording";
        return cleaned.toLowerCase(Locale.ROOT);
    }
}
