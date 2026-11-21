package com.learn2playmusic.core.scoring;

/**
 * The result of a full performance evaluation.
 * <p>
 * The attainable maximum depends on the selected difficulty and the length
 * of the piece (see {@link ScoringEngine#maxScore}). The streak multiplier is
 * already included in {@link #finalScore}.
 */
public class ScoreResult {
    /** Points earned before applying the streak multiplier. */
    public final double baseScore;

    /** Highest attainable score for this piece and difficulty. */
    public final double maxPossibleScore;

    /** Final score including the streak multiplier, never above maxPossibleScore. */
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