package com.learn2playmusic.core.scoring;

import com.learn2playmusic.core.model.Note;

import java.util.Arrays;
import java.util.List;

/**
 * Core scoring logic for the Learn2PlayMusic game.
 * <p>
 * Scoring rules (as specified by the user):
 * <ul>
 *   <li>Maximum raw score is 1000.</li>
 *   <li>Hit every note for the correct time and at the correct time → 1000 points.</li>
 *   <li>Dynamic score based on piece size (the total number of expected notes).</li>
 *   <li>Streak bonus multiplies the base score.</li>
 *   <li>Pitch tolerance: ±50¢ = full points; 0¢–200¢ linearly falls off to 0.</li>
 *   <li>Timing tolerance: ±30 ms = full points; 0–150 ms linearly falls off to 0.</li>
 * </ul>
 */
public final class ScoringEngine {

    /** Full-credit pitch window in cents (±). */
    private static final int PITCH_FULL_CREDIT_CENTS = 50; // ±50¢ = full credit

    /** Maximum pitch deviation (cents) before score drops to 0. */
    private static final int PITCH_MAX_CENTS = 200;

    /** Full-credit timing window in milliseconds (±). */
    private static final int TIMING_FULL_CREDIT_MS = 30; // ±30 ms = full credit

    /** Maximum timing deviation (ms) before score drops to 0. */
    private static final int TIMING_MAX_MS = 150;

    /** Easy mode: a note counts as right when it is within ±50¢ of the expected pitch. */
    private static final int EASY_PITCH_CENTS = 50;

    /** Medium mode: forgiving onset window; duration is still a TODO. */
    private static final int MEDIUM_TIMING_FULL_CREDIT_MS = 250;
    private static final int MEDIUM_TIMING_MAX_MS = 500;

    /** How many points are awarded for a note that passes both pitch and timing windows. */
    private static final double POINTS_PER_CORRECT_NOTE = 1000.0;

    /** Streak multiplier factor per consecutive correct note (×1.05). */
    private static final double STREAK_MULTIPLIER = 1.05;

    /** Minimum streak length to start seeing a bonus (e.g., first 3 notes). */
    private static final int STREAK_START_LENGTH = 3;

    private ScoringEngine() { }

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
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, 0,
                pitchCorrect, true, pitchCorrect, pitchCorrect);
    }

    /**
     * Medium: right note with a forgiving onset window.
     * TODO: take note duration into account (held too short / too long).
     */
    private static ScoredNote evaluateMedium(Note expected, int detectedMs, int detectedMidiNote,
                                             int pitchCentsDeviation, int timingMsDeviation) {
        double pitchScore = credit(pitchCentsDeviation,
                PITCH_FULL_CREDIT_CENTS, PITCH_MAX_CENTS);
        double timingScore = credit(timingMsDeviation,
                MEDIUM_TIMING_FULL_CREDIT_MS, MEDIUM_TIMING_MAX_MS);
        boolean pitchCorrect = pitchScore > 0;
        boolean timingCorrect = timingScore > 0;
        boolean correct = pitchCorrect && timingCorrect;
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation,
                correct, timingCorrect, pitchCorrect, correct);
    }

    /** Hard ("real"): right note at the right time, using the tight windows. */
    private static ScoredNote evaluateStrict(Note expected, int detectedMs, int detectedMidiNote,
                                             int pitchCentsDeviation, int timingMsDeviation) {
        double pitchScore = credit(pitchCentsDeviation,
                PITCH_FULL_CREDIT_CENTS, PITCH_MAX_CENTS);
        double timingScore = credit(timingMsDeviation,
                TIMING_FULL_CREDIT_MS, TIMING_MAX_MS);
        boolean pitchCorrect = pitchScore > 0;
        boolean timingCorrect = timingScore > 0;
        boolean correct = pitchCorrect && timingCorrect;
        return new ScoredNote(expected, detectedMs, detectedMidiNote,
                pitchCentsDeviation, timingMsDeviation,
                correct, timingCorrect, pitchCorrect, correct);
    }

    /** Linear credit: full inside the full-credit window, 0 at max, clamped. */
    private static double credit(int deviation, int fullCredit, int max) {
        int abs = Math.abs(deviation);
        if (abs <= fullCredit) return 1.0;
        if (abs >= max) return 0.0;
        return 1.0 - (double) (abs - fullCredit) / (max - fullCredit);
    }

    /**
     * Evaluate a full performance against a sequence of detected notes.
     * <p>
     * The caller must feed the detected notes in chronological order
     * (matching the expected {@link Note} order). Unknown or missed notes
     * are passed with detectedMs=-1 and detectedMidiNote=-1.
     *
     * @param score the parsed {@link Score} containing expected notes and tempo.
     * @param detectedNotes an array of {detectedMs, detectedMidiNote} pairs,
     *   parallel to expectedNotes. Use -1 for a missed note.
     * @return the {@link ScoreResult} containing baseScore, finalScore, streak info.
     */
    public static ScoreResult evaluatePerformance(
            com.learn2playmusic.core.model.Score score,
            int[][] detectedNotes) {
        List<Note> expectedNotes = score.getNotes();
        int noteCount = expectedNotes.size();

        // If no detection data is supplied, assume all notes are missed.
        if (detectedNotes == null || detectedNotes.length == 0) {
            detectedNotes = new int[noteCount][2];
            for (int i = 0; i < noteCount; i++) {
                detectedNotes[i][0] = -1; // no detection timestamp
                detectedNotes[i][1] = -1; // no MIDI note
            }
        }

        // Ensure we have the right number of detections
        if (detectedNotes.length != noteCount) {
            throw new IllegalArgumentException(
                    "detectedNotes length (" + detectedNotes.length
                            + ") must match expected note count (" + noteCount + ")");
        }

        ScoredNote[] results = new ScoredNote[noteCount];
        int streakLength = 0;
        int maxStreak = 0;
        boolean hadStreak = false;

        double totalBaseScore = 0.0;

        double tempoBpm = score.getTempoBpm();
        int divisions = score.getDivisions();

        for (int i = 0; i < noteCount; i++) {
            int detectedMs = detectedNotes[i][0];
            int detectedMidiNote = detectedNotes[i][1];
            Note expected = expectedNotes.get(i);

            int pitchCentsDeviation = 0;
            int timingMsDeviation = 0;

            if (detectedMs >= 0) {
                // Compute expected start time in ms for this note.
                // MusicXML divisions = ticks per quarter note.
                // 1 quarter note = 60_000 ms / tempo (beats per minute).
                double msPerQuarter = 60_000.0 / tempoBpm;
                double expectedStartMs = expected.startTick * (msPerQuarter / divisions);
                timingMsDeviation = detectedMs - (int) Math.round(expectedStartMs);
            } else {
                // Missed note — use a deviation far outside the window so it fails.
                timingMsDeviation = Integer.MAX_VALUE / 2;
            }

            // Pitch deviation: compute cents between expected and detected MIDI notes.
            // If either note is a rest (midiNote == -1) we treat it as 0 deviation.
            if (expected.midiNote >= 0 && detectedMidiNote >= 0) {
                int midiDiff = detectedMidiNote - expected.midiNote;
                // cents = 1200 * log2(2^(diff/12)) = diff * 100
                pitchCentsDeviation = midiDiff * 100;
            } else {
                // Missed note or rest — use a deviation far outside the window so it fails.
                pitchCentsDeviation = Integer.MAX_VALUE / 2;
            }

            // Evaluate the note
            ScoredNote scored = evaluate(expected, detectedMs, detectedMidiNote,
                    pitchCentsDeviation, timingMsDeviation);
            results[i] = scored;

            // Streak logic
            if (scored.streakContinuing) {
                streakLength++;
                if (streakLength >= STREAK_START_LENGTH) {
                    hadStreak = true;
                }
            } else {
                if (streakLength > maxStreak) {
                    maxStreak = streakLength;
                }
                streakLength = 0;
            }

            // Add per-note base score
            if (scored.wasCorrect) {
                totalBaseScore += POINTS_PER_CORRECT_NOTE / noteCount;
            }
        }

        // Update maxStreak with any streak that ended at the end of the loop.
        if (streakLength > maxStreak) {
            maxStreak = streakLength;
        }

        // Compute streak multiplier
        double multiplier = 1.0;
        if (hadStreak) {
            // Bonus applies after the first STREAK_START_LENGTH notes.
            int bonusNotes = Math.max(0, streakLength - STREAK_START_LENGTH + 1);
            multiplier = Math.pow(STREAK_MULTIPLIER, bonusNotes);
        }

        double finalScore = totalBaseScore * multiplier;
        // Final score is capped at 1000 (perfect score) at all times.
        if (finalScore > 1000) finalScore = 1000;

        return new ScoreResult(totalBaseScore, 1000.0, finalScore, maxStreak, hadStreak, results);
    }
}