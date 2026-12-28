package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.desktop.audio.Mp3Converter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Exports the files for a completed run on demand: the staged WAV is encoded
 * to MP3 and a Prima Vista round also writes the MusicXML that was generated
 * for that exact run. Existing files are never overwritten.
 */
public final class PerformanceExporter implements AutoCloseable {

    public record Result(List<Path> files) { }

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "performance-export");
        thread.setDaemon(true);
        return thread;
    });

    /** Export in the background; the future completes with the written files. */
    public CompletableFuture<Result> exportAsync(Path destinationDir, String title,
                                                 String musicXml, Path stagedWav,
                                                 long trimLeadNs) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return exportFiles(destinationDir, title, musicXml, stagedWav, trimLeadNs);
            } catch (Exception ex) {
                throw new CompletionException(ex);
            }
        }, executor);
    }

    /** Synchronous export, also used directly by tests. */
    public static Result exportFiles(Path destinationDir, String title, String musicXml,
                                     Path stagedWav, long trimLeadNs) throws Exception {
        if (destinationDir == null) throw new IllegalArgumentException("Choose an export folder");
        boolean exportMp3 = stagedWav != null && Files.isRegularFile(stagedWav);
        boolean exportXml = musicXml != null && !musicXml.isEmpty();
        if (!exportMp3 && !exportXml) {
            throw new IllegalStateException("No audio or MusicXML is available for this run");
        }

        Path dir = destinationDir.toAbsolutePath().normalize();
        Files.createDirectories(dir);
        String base = sanitize(title);
        String stem = nextAvailableStem(dir, base, exportMp3, exportXml);

        Path tempMp3 = null;
        Path tempXml = null;
        List<Path> written = new ArrayList<>();
        try {
            if (exportMp3) {
                tempMp3 = Files.createTempFile(dir, ".l2p-export-", ".mp3.tmp");
                Mp3Converter.encode(stagedWav, tempMp3, trimLeadNs);
            }
            if (exportXml) {
                tempXml = Files.createTempFile(dir, ".l2p-export-", ".xml.tmp");
                Files.writeString(tempXml, musicXml, StandardCharsets.UTF_8);
            }

            if (exportMp3) {
                Path target = dir.resolve(stem + ".mp3");
                moveIntoPlace(tempMp3, target);
                tempMp3 = null;
                written.add(target);
            }
            if (exportXml) {
                Path target = dir.resolve(stem + ".xml");
                moveIntoPlace(tempXml, target);
                tempXml = null;
                written.add(target);
            }
            return new Result(List.copyOf(written));
        } finally {
            deleteQuietly(tempMp3);
            deleteQuietly(tempXml);
        }
    }

    private static String nextAvailableStem(Path dir, String base,
                                            boolean mp3, boolean xml) {
        for (int index = 1; index < 10_000; index++) {
            String stem = index == 1 ? base : base + "-" + index;
            boolean conflict = (mp3 && Files.exists(dir.resolve(stem + ".mp3")))
                    || (xml && Files.exists(dir.resolve(stem + ".xml")));
            if (!conflict) return stem;
        }
        throw new IllegalStateException("Could not find a free export file name for " + base);
    }

    private static void moveIntoPlace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // A leftover temp export is harmless.
        }
    }

    /** Turn a score title into a safe, readable file-name stem. */
    public static String sanitize(String title) {
        if (title == null || title.isBlank()) return "recording";
        String cleaned = title.replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        if (cleaned.isEmpty()) return "recording";
        return cleaned.toLowerCase(Locale.ROOT);
    }

    /** Wait for any queued export to finish (used before shutting down). */
    public void awaitIdle() {
        try {
            executor.submit(() -> { }).get(30, TimeUnit.SECONDS);
        } catch (Exception ex) {
            System.err.println("Timed out finishing export: " + ex.getMessage());
        }
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
