package com.learn2playmusic.core.scoring;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;

import java.util.List;

/**
 * Core scoring logic for the Learn2PlayMusic game.
 *
 * <p>Points depend on the length of the piece and the selected difficulty:
 * a short exercise cannot earn as much as a full-length score. The absolute
 * caps are 500 (Easy), 750 (Medium) and 1000 (Hard). A cap is only reached by
 * playing every note well with an unbroken streak — {@link ScoreTracker}
 * spreads the points across the notes so this cannot happen early.
 *
 * <p>Per-note judging windows:
 * <ul>
 *   <li>Easy: pitch within ±50¢; timing ignored.</li>
 *   <li>Medium: pitch ±50¢ full / ±200¢ max, timing ±250ms full / ±500ms max
 *       (duration scoring is still a TODO).</li>
 *   <li>Hard: pitch ±50¢ full / ±200¢ max, timing ±30ms full / ±150ms max.</li>
 * </ul>
 */
public final class ScoringEngine {

    /** Full-credit pitch window in cents (±). */
    private static final int PITCH_FULL_CREDIT_CENTS = 50;

    /** Maximum pitch deviation (cents) before score drops to 0. */
    private static final int PITCH_MAX_CENTS = 200;

    /** Full-credit timing window in milliseconds (±). */
    private static final int TIMING_FULL_CREDIT_MS = 30;

    /** Maximum timing deviation (ms) before score drops to 0. */
    private static final int TIMING_MAX_MS = 150;

    /** Easy mode: a note counts as right when it is within ±50¢ of the expected pitch. */
    private static final int EASY_PITCH_CENTS = 50;

    /** Medium mode: forgiving onset window; duration is still a TODO. */
    private static final int MEDIUM_TIMING_FULL_CREDIT_MS = 250;
    private static final int MEDIUM_TIMING_MAX_MS = 500;

    /**
     * Piece length (in notes) treated as a full-length score. Shorter pieces
     * get a proportionally lower maximum score.
     */
    public static final int REFERENCE_NOTE_COUNT = 100;

    /** Minimum streak length before the "had a streak" flag is set. */
    private static final int STREAK_START_LENGTH = 3;

    private ScoringEngine() { }

    /** Highest attainable score for a piece of this length on this difficulty. */
    public static double maxScore(Difficulty difficulty, int noteCount) {
        double cap = switch (difficulty) {
            case EASY -> 500.0;
            case MEDIUM -> 750.0;
            case HARD -> 1000.0;
        };
        if (noteCount <= 0) return 0.0;
        return cap * Math.min(1.0, noteCount / (double) REFERENCE_NOTE_COUNT);
    }

    /** Evaluate a single note using the strict (hard) rules. */
    public static ScoredNote evaluate(Note expected, int detectedMs, int detectedMidiNote,
                                      int pitchCentsDeviation, int timingMsDeviation) {
        return evaluate(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation, Difficulty.HARD);
    }

    /** Evaluate a single note using the rules of the selected difficulty. */
    public static ScoredNote evaluate(Note expected, int detectedMs, int detectedMidiNote,
                                      int pitchCentsDeviation, int timingMsDeviation,
                                      Difficulty difficulty) {
        if (difficulty == Difficulty.EASY) {
            return evaluateEasy(expected, detectedMs, detectedMidiNote, pitchCentsDeviation);
        }
        if (difficulty == Difficulty.MEDIUM) {
            return evaluateMedium(expected, detectedMs, detectedMidiNote,
                    pitchCentsDeviation, timingMsDeviation);
        }
        return evaluateStrict(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation);
    }

    /**
     * Easy: play the right note, whenever you like. Timing and duration are
     * deliberately ignored so a beginner can focus on pitch only.
     */
    private static ScoredNote evaluateEasy(Note expected, int detectedMs, int detectedMidiNote,
                                           int pitchCentsDeviation) {
        boolean pitchCorrect = Math.abs(pitchCentsDeviation) <= EASY_PITCH_CENTS;
        double quality = pitchCorrect ? 1.0 : 0.0;
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, 0,
                pitchCorrect, true, pitchCorrect, pitchCorrect, quality);
    }

    /**
     * Medium: right note with a forgiving onset window.
     * TODO: take note duration into account (held too short / too long).
     */
    private static ScoredNote evaluateMedium(Note expected, int detectedMs, int detectedMidiNote,
                                             int pitchCentsDeviation, int timingMsDeviation) {
        double pitchCredit = credit(pitchCentsDeviation,
                PITCH_FULL_CREDIT_CENTS, PITCH_MAX_CENTS);
        double timingCredit = credit(timingMsDeviation,
                MEDIUM_TIMING_FULL_CREDIT_MS, MEDIUM_TIMING_MAX_MS);
        double quality = pitchCredit * timingCredit;
        boolean pitchCorrect = pitchCredit > 0;
        boolean timingCorrect = timingCredit > 0;
        boolean correct = quality > 0;
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation,
                correct, timingCorrect, pitchCorrect, correct, quality);
    }

    /** Hard ("real"): right note at the right time, using the tight windows. */
    private static ScoredNote evaluateStrict(Note expected, int detectedMs, int detectedMidiNote,
                                             int pitchCentsDeviation, int timingMsDeviation) {
        double pitchCredit = credit(pitchCentsDeviation,
                PITCH_FULL_CREDIT_CENTS, PITCH_MAX_CENTS);
        double timingCredit = credit(timingMsDeviation,
                TIMING_FULL_CREDIT_MS, TIMING_MAX_MS);
        double quality = pitchCredit * timingCredit;
        boolean pitchCorrect = pitchCredit > 0;
        boolean timingCorrect = timingCredit > 0;
        boolean correct = quality > 0;
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation,
                correct, timingCorrect, pitchCorrect, correct, quality);
    }

    /** Linear credit: full inside the full-credit window, 0 at max, clamped. */
    private static double credit(int deviation, int fullCredit, int max) {
        int abs = Math.abs(deviation);
        if (abs <= fullCredit) return 1.0;
        if (abs >= max) return 0.0;
        return 1.0 - (double) (abs - fullCredit) / (max - fullCredit);
    }

    /** Evaluate a full performance using the hard rules. */
    public static ScoreResult evaluatePerformance(Score score, int[][] detectedNotes) {
        return evaluatePerformance(score, detectedNotes, Difficulty.HARD);
    }

    /**
     * Evaluate a full performance against a sequence of detected notes.
     *
     * @param score the parsed score containing expected notes and tempo.
     * @param detectedNotes parallel {detectedMs, detectedMidiNote} pairs;
     *   use -1 for a missed note. Rests need no detection: {-1, -1} counts as
     *   an observed rest (full credit), a note during a rest counts as a miss.
     */
    public static ScoreResult evaluatePerformance(Score score, int[][] detectedNotes,
                                                  Difficulty difficulty) {
        List<Note> expectedNotes = score.getNotes();
        int noteCount = expectedNotes.size();

        if (detectedNotes == null || detectedNotes.length == 0) {
            detectedNotes = new int[noteCount][2];
            for (int i = 0; i < noteCount; i++) {
                detectedNotes[i][0] = -1;
                detectedNotes[i][1] = -1;
            }
        }
        if (detectedNotes.length != noteCount) {
            throw new IllegalArgumentException(
                    "detectedNotes length (" + detectedNotes.length
                            + ") must match expected note count (" + noteCount + ")");
        }

        ScoredNote[] results = new ScoredNote[noteCount];
        ScoreTracker tracker = new ScoreTracker(noteCount, difficulty);
        double tempoBpm = score.getTempoBpm();
        int divisions = score.getDivisions();

        for (int i = 0; i < noteCount; i++) {
            int detectedMs = detectedNotes[i][0];
            int detectedMidiNote = detectedNotes[i][1];
            Note expected = expectedNotes.get(i);

            if (expected.isRest) {
                // A rest asks for silence: no detection during it means it was
                // observed correctly. Rests keep the streak alive so a clean
                // performance (e.g. an MP3 exported from the score) can reach
                // the cap. A detected note during a rest is a mistake.
                boolean observed = detectedMidiNote < 0;
                ScoredNote scored = new ScoredNote(expected, detectedMs, detectedMidiNote,
                        0, 0, observed, observed, observed, observed, observed ? 1.0 : 0.0);
                results[i] = scored;
                tracker.add(scored);
                continue;
            }

            int pitchCentsDeviation;
            int timingMsDeviation;
            if (detectedMs >= 0) {
                double msPerQuarter = 60_000.0 / tempoBpm;
                double expectedStartMs = expected.startTick * (msPerQuarter / divisions);
                timingMsDeviation = detectedMs - (int) Math.round(expectedStartMs);
            } else {
                timingMsDeviation = Integer.MAX_VALUE / 2;
            }

            if (expected.midiNote >= 0 && detectedMidiNote >= 0) {
                pitchCentsDeviation = (detectedMidiNote - expected.midiNote) * 100;
            } else {
                pitchCentsDeviation = Integer.MAX_VALUE / 2;
            }

            ScoredNote scored = evaluate(expected, detectedMs, detectedMidiNote,
                    pitchCentsDeviation, timingMsDeviation, difficulty);
            results[i] = scored;
            tracker.add(scored);
        }

        return new ScoreResult(tracker.getBaseScore(), tracker.getMaxScore(),
                tracker.getScore(), tracker.getMaxStreak(),
                tracker.getMaxStreak() >= STREAK_START_LENGTH, results);
    }
}
