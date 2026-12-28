package com.learn2playmusic.desktop.audio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads and writes the macOS <em>system</em> input volume (the slider in
 * Sound settings), which sets the microphone gain before the ADC — unlike
 * the software gain in {@link MicInput} it can prevent clipping instead of
 * merely turning a clipped signal down afterwards.
 *
 * <p>Java Sound exposes no gain control at all for the microphone line on
 * macOS (verified: zero controls on the default target line), so this goes
 * through {@code osascript}: {@code get volume settings} to read and
 * {@code set volume input volume N} to write. The value is left as set on
 * exit, exactly like dragging the slider in Sound settings. On non-macOS
 * platforms every operation is unavailable.
 *
 * <p>Writes from the tuner slider go through {@link #setPercentAsync(int)},
 * which coalesces a drag into a single pending value on a daemon worker
 * thread: the slider thread never blocks on a subprocess, and only the
 * latest value is sent.
 */
public final class SystemInputVolume {

    private static final Pattern INPUT_VOLUME = Pattern.compile("input volume:\\s*(\\d+)");
    private static final long TIMEOUT_SECONDS = 5;

    private static final Object LOCK = new Object();
    private static final AtomicInteger PENDING = new AtomicInteger(-1);
    private static boolean workerActive = false;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "system-input-volume");
        thread.setDaemon(true);
        return thread;
    });

    private SystemInputVolume() {
    }

    /** True on macOS, the only platform with an {@code osascript} backend. */
    public static boolean isAvailable() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    }

    public static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    /** Parse the input volume out of {@code get volume settings} output. */
    public static OptionalInt parsePercent(String output) {
        if (output == null) return OptionalInt.empty();
        Matcher matcher = INPUT_VOLUME.matcher(output);
        if (!matcher.find()) return OptionalInt.empty();
        try {
            return OptionalInt.of(clampPercent(Integer.parseInt(matcher.group(1))));
        } catch (NumberFormatException ex) {
            return OptionalInt.empty();
        }
    }

    /** Current system input volume (0-100), or empty when unavailable. Blocks briefly. */
    public static OptionalInt getPercent() {
        if (!isAvailable()) return OptionalInt.empty();
        return runOsascript("get volume settings").flatMap(out -> {
            OptionalInt parsed = parsePercent(out);
            return parsed.isPresent() ? Optional.of(parsed) : Optional.empty();
        }).orElse(OptionalInt.empty());
    }

    /** Set the system input volume (0-100). Returns false when unavailable. Blocks briefly. */
    public static boolean setPercent(int percent) {
        if (!isAvailable()) return false;
        return runOsascript("set volume input volume " + clampPercent(percent)).isPresent();
    }

    /** Read on the worker thread; the callback also runs there. */
    public static void getPercentAsync(Consumer<OptionalInt> onResult) {
        WORKER.execute(() -> onResult.accept(getPercent()));
    }

    /**
     * Queue a write, replacing any not-yet-sent value. Safe to call on every
     * slider movement; the final value of a drag is always applied.
     */
    public static void setPercentAsync(int percent) {
        PENDING.set(clampPercent(percent));
        synchronized (LOCK) {
            if (workerActive) return;
            workerActive = true;
        }
        WORKER.execute(() -> {
            while (true) {
                int value = PENDING.getAndSet(-1);
                if (value >= 0) {
                    setPercent(value);
                    continue;
                }
                synchronized (LOCK) {
                    if (PENDING.get() >= 0) continue;
                    workerActive = false;
                    return;
                }
            }
        });
    }

    private static Optional<String> runOsascript(String script) {
        Process process;
        try {
            process = new ProcessBuilder("osascript", "-e", script)
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException ex) {
            return Optional.empty();
        }
        try {
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return Optional.empty();
            }
            if (process.exitValue() != 0) return Optional.empty();
            return Optional.of(new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).trim());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return Optional.empty();
        } catch (IOException ex) {
            return Optional.empty();
        }
    }
}
