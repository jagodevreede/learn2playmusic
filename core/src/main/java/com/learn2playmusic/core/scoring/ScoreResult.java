package com.learn2playmusic.core.scoring;

/**
 * The result of a full performance evaluation.
 * <p>
 * The total score is normalized to a 0‑1000 scale based on the number of
 * expected notes in the loaded piece. A streak multiplier can boost the
 * final score above the base value.
 */
public class ScoreResult {
    /** The raw score before any streak multiplier, 0‑1000. */
    public final double baseScore;

    /** The maximum possible raw score if every note were perfect, always 1000. */
    public final double maxPossibleScore;

    /** Streak‑adjusted final score. May be > maxPossibleScore if streak bonus is active. */
    public final double finalScore;

    /** Number of consecutive correct notes that contributed to the streak. */
    public final int streakLength;

    /** Whether the player kept a streak going throughout the evaluation. */
    public final boolean hadStreak;

    /** Detailed per‑note results. */
    public final ScoredNote[] notes;

    /** Creates a new score result. */
    public ScoreResult(double baseScore, double maxPossibleScore,
                       double finalScore, int streakLength,
                       boolean hadStreak, ScoredNote[] notes) {
        this.baseScore = baseScore;
        this.maxPossibleScore = maxPossibleScore;
        this.finalScore = finalScore;
        this.streakLength = streakLength;
        this.hadStreak = hadStreak;
        this.notes = notes;
    }

    @Override
    public String toString() {
        return String.format("ScoreResult: base=%.1f/%.1f (final=%.1f) streak=%d%s",
                baseScore, maxPossibleScore, finalScore, streakLength,
                hadStreak ? " (streak bonus active)" : "");
    }
}