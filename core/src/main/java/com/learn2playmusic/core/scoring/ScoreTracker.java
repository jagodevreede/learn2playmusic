package com.learn2playmusic.core.scoring;

/**
 * Accumulates live note results into a score.
 *
 * <p>The attainable maximum scales with the length of the piece: a ten-note
 * exercise can never earn as many points as a full-length, two-page score.
 * The absolute caps are 500 (Easy), 750 (Medium) and 1000 (Hard).
 *
 * <p>Points are awarded per note according to its quality and the current
 * streak. The per-note value is chosen so that a flawless performance with an
 * unbroken streak lands exactly on the maximum; any mistake lowers both the
 * quality and the streak multiplier, so the cap cannot be reached early.
 */
public final class ScoreTracker {

    /** Streak length at which the bonus stops growing. */
    private static final double MAX_MULTIPLIER = 2.0;
    /** Extra multiplier per consecutive correct note. */
    private static final double MULTIPLIER_STEP = 0.05;

    private final int noteCount;
    private final Difficulty difficulty;
    private final double maxScore;
    private final double basePerNote;

    private double score;
    private double baseScore;  // same notes, without the streak multiplier
    private int currentStreak;
    private int maxStreak;
    private int judged;

    public ScoreTracker(int noteCount, Difficulty difficulty) {
        this.noteCount = Math.max(0, noteCount);
        this.difficulty = difficulty;
        this.maxScore = ScoringEngine.maxScore(difficulty, this.noteCount);

        double totalWeight = 0.0;
        for (int streak = 1; streak <= this.noteCount; streak++) {
            totalWeight += multiplierFor(streak);
        }
        this.basePerNote = totalWeight > 0.0 ? maxScore / totalWeight : 0.0;
    }

    /** Adds one judged note to the running score. */
    public void add(ScoredNote note) {
        double quality = Math.max(0.0, Math.min(1.0, note.quality));
        judged++;

        if (quality > 0.0) {
            currentStreak++;
            maxStreak = Math.max(maxStreak, currentStreak);
        } else {
            currentStreak = 0;
        }

        baseScore += basePerNote * quality;
        score = Math.min(maxScore, score + basePerNote * quality * multiplierFor(currentStreak));
    }

    /** Multiplier applied after the given number of consecutive correct notes. */
    public static double multiplierFor(int streak) {
        if (streak <= 0) return 1.0;
        return Math.min(MAX_MULTIPLIER, 1.0 + MULTIPLIER_STEP * (streak - 1));
    }

    public double getScore() {
        return score;
    }

    /** Points earned if the streak multiplier were ignored. */
    public double getBaseScore() {
        return baseScore;
    }

    /** Highest attainable score for this piece and difficulty. */
    public double getMaxScore() {
        return maxScore;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public int getMaxStreak() {
        return maxStreak;
    }

    public int getJudgedCount() {
        return judged;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }
}
