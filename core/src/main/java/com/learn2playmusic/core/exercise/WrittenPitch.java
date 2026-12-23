package com.learn2playmusic.core.exercise;

import java.util.Map;

/**
 * A written pitch (before instrument transposition), including its exact
 * spelling. Keeping the step and accidental separate from the MIDI number is
 * what lets the generator engrave F# in G major and Gb in a descending
 * chromatic scale instead of choosing one spelling everywhere.
 */
public record WrittenPitch(String step, int alter, int octave) {

    private static final Map<String, Integer> NATURAL_SEMITONES = Map.of(
            "C", 0, "D", 2, "E", 4, "F", 5, "G", 7, "A", 9, "B", 11);

    public WrittenPitch {
        if (step == null || !NATURAL_SEMITONES.containsKey(step)) {
            throw new IllegalArgumentException("Unknown pitch step: " + step);
        }
        if (alter < -1 || alter > 1) {
            throw new IllegalArgumentException("Only single sharps/flats are supported");
        }
        if (octave < 0 || octave > 8) {
            throw new IllegalArgumentException("Octave out of range: " + octave);
        }
    }

    public static WrittenPitch of(String step, int octave) {
        return new WrittenPitch(step, 0, octave);
    }

    /** MIDI note number at written pitch (C4 = 60). */
    public int midi() {
        return 12 * (octave + 1) + NATURAL_SEMITONES.get(step) + alter;
    }

    /** Human-readable written pitch, e.g. {@code B♭4} or {@code F♯5}. */
    public String displayName() {
        String accidental = switch (alter) {
            case 1 -> "\u266F";
            case -1 -> "\u266D";
            default -> "";
        };
        return step + accidental + octave;
    }
}
