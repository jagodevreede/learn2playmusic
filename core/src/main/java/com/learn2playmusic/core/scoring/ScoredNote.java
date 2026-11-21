package com.learn2playmusic.core.scoring;

import com.learn2playmusic.core.model.Note;

/**
 * A single note evaluation result.
 * <p>
 * One of {@link #wasCorrect()} / {@link #wasTimingCorrect()} / {@link #wasPitchCorrect()}
 * will be false when the player's performance does not meet the acceptance window
 * for that dimension.
 */
public class ScoredNote {
    /** The expected note from the score. */
    public final Note expected;

    /** The detection timestamp (ms since piece start) when the player's note was heard, or -1 if none. */
    public final int detectedAtMs;

    /** The detected MIDI note from the player, or -1 if no detection. */
    public final int detectedMidiNote;

    /** Pitch deviation in cents: positive = sharp, negative = flat. 0 = perfectly in tune. */
    public final int pitchCentsDeviation;

    /** Onset timing deviation in milliseconds: positive = late, negative = early. */
    public final int timingMsDeviation;

    /** True if the note passed all acceptance windows (pitch + timing). */
    public final boolean wasCorrect;

    /** True if timing was within the allowed window (irrespective of pitch). */
    public final boolean wasTimingCorrect;

    /** True if pitch was within the allowed window (irrespective of timing). */
    public final boolean wasPitchCorrect;

    /** True if this note contributed to the current streak (i.e., wasCorrect && previous was also correct). */
    public final boolean streakContinuing;

    /** Performance quality 0..1 for the selected difficulty; 1 = full credit. */
    public final double quality;

    public ScoredNote(Note expected, int detectedAtMs, int detectedMidiNote,
                      int pitchCentsDeviation, int timingMsDeviation,
                      boolean wasCorrect, boolean wasTimingCorrect, boolean wasPitchCorrect,
                      boolean streakContinuing, double quality) {
        this.expected = expected;
        this.detectedAtMs = detectedAtMs;
        this.detectedMidiNote = detectedMidiNote;
        this.pitchCentsDeviation = pitchCentsDeviation;
        this.timingMsDeviation = timingMsDeviation;
        this.wasCorrect = wasCorrect;
        this.wasTimingCorrect = wasTimingCorrect;
        this.wasPitchCorrect = wasPitchCorrect;
        this.streakContinuing = streakContinuing;
        this.quality = quality;
    }

    public Note getExpected() {
        return expected;
    }

    public boolean wasCorrect() {
        return wasCorrect;
    }

    public boolean wasTimingCorrect() {
        return wasTimingCorrect;
    }

    public boolean wasPitchCorrect() {
        return wasPitchCorrect;
    }

    /** Quality of this note (0..1) for the active difficulty. */
    public double quality() {
        return quality;
    }

    @Override
    public String toString() {
        String s = String.format("%s | pitchDev=%d cents | timing=%dms | correct=%b",
                expected, pitchCentsDeviation, timingMsDeviation, wasCorrect);
        if (detectedAtMs >= 0) {
            s += String.format(" | detected@%dms midi=%d", detectedAtMs, detectedMidiNote);
        }
        return s;
    }
}