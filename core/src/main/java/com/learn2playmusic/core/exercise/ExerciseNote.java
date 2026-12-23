package com.learn2playmusic.core.exercise;

/**
 * One pitched note in an exercise. Durations are in ticks with four ticks per
 * quarter note, matching the MusicXML divisions used by the generator.
 */
public record ExerciseNote(WrittenPitch pitch, int ticks) {

    public static final int SIXTEENTH = 1;
    public static final int EIGHTH = 2;
    public static final int QUARTER = 4;
    public static final int HALF = 8;
    public static final int WHOLE = 16;

    public ExerciseNote {
        if (pitch == null) throw new IllegalArgumentException("Exercise notes need a pitch");
        if (ticks <= 0) throw new IllegalArgumentException("Duration must be positive");
    }

    public static ExerciseNote quarter(WrittenPitch pitch) {
        return new ExerciseNote(pitch, QUARTER);
    }

    public static ExerciseNote half(WrittenPitch pitch) {
        return new ExerciseNote(pitch, HALF);
    }

    public static ExerciseNote whole(WrittenPitch pitch) {
        return new ExerciseNote(pitch, WHOLE);
    }
}
