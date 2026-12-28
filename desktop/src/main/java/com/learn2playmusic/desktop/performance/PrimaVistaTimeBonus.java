package com.learn2playmusic.desktop.performance;

import com.learn2playmusic.core.exercise.PrimaVistaGenerator;

/**
 * Prima Vista's time dimension: 100 bonus points for finishing the canonical
 * 16-bar, 4/4 score at 72 BPM (64 quarter notes = 53.333 s). The bonus drains
 * linearly to zero at twice that duration.
 */
public final class PrimaVistaTimeBonus {

    public static final int MAX_BONUS = 100;

    /** Exact score duration in milliseconds: 16 bars * 4 beats at 72 BPM. */
    public static final double IDEAL_DURATION_MS =
            PrimaVistaGenerator.MEASURE_COUNT
                    * (double) PrimaVistaGenerator.NOTES_PER_MEASURE
                    * 60_000.0 / PrimaVistaGenerator.TEMPO_BPM;

    private PrimaVistaTimeBonus() { }

    /** Remaining bonus fraction (0..1): full through ideal, zero at twice ideal. */
    public static double fractionFor(double elapsedMs) {
        if (elapsedMs <= 0.0) return 1.0;
        if (!Double.isFinite(elapsedMs)) return 0.0;
        double remaining = (2.0 * IDEAL_DURATION_MS - elapsedMs) / IDEAL_DURATION_MS;
        return Math.max(0.0, Math.min(1.0, remaining));
    }

    /** Rounded bonus points, 0..100. */
    public static int bonusFor(double elapsedMs) {
        return (int) Math.round(MAX_BONUS * fractionFor(elapsedMs));
    }

    /** Rounded ideal duration in milliseconds (53,333 ms). */
    public static long idealDurationMs() {
        return Math.round(IDEAL_DURATION_MS);
    }
}
