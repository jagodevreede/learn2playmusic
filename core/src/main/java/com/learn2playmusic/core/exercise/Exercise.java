package com.learn2playmusic.core.exercise;

import java.util.List;

/**
 * A generated exercise level. Notes are written pitches in 4/4 time; every
 * bar must be complete and no note may cross a barline. The generator can then
 * place barlines automatically without needing per-note measure input.
 */
public final class Exercise {

    private static final int BAR_TICKS = 4 * 4;

    private final String id;
    private final String title;
    private final int tempoBpm;
    private final int fifths;
    private final List<ExerciseNote> notes;
    private final int barCount;
    private final WrittenPitch lowest;
    private final WrittenPitch highest;

    public Exercise(String id, String title, int tempoBpm, int fifths,
                    List<ExerciseNote> notes) {
        if (id == null || !id.matches("[a-z0-9-]+/[a-z0-9-]+")) {
            throw new IllegalArgumentException("Exercise id must look like family/level: " + id);
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Exercise title is required");
        }
        if (tempoBpm < 20 || tempoBpm > 300) {
            throw new IllegalArgumentException("Tempo out of range: " + tempoBpm);
        }
        if (fifths < -7 || fifths > 7) {
            throw new IllegalArgumentException("Key signature out of range: " + fifths);
        }
        if (notes == null || notes.isEmpty()) {
            throw new IllegalArgumentException("Exercise needs at least one note");
        }

        int cursor = 0;
        int bars = 0;
        WrittenPitch low = null;
        WrittenPitch high = null;
        for (ExerciseNote note : notes) {
            if (cursor + note.ticks() > BAR_TICKS) {
                throw new IllegalArgumentException(
                        "Note crosses a barline near tick " + (bars * BAR_TICKS + cursor));
            }
            cursor += note.ticks();
            if (cursor == BAR_TICKS) {
                cursor = 0;
                bars++;
            }
            WrittenPitch pitch = note.pitch();
            if (low == null || pitch.midi() < low.midi()) low = pitch;
            if (high == null || pitch.midi() > high.midi()) high = pitch;
        }
        if (cursor != 0) {
            throw new IllegalArgumentException("Exercise does not end on a barline");
        }

        this.id = id;
        this.title = title;
        this.tempoBpm = tempoBpm;
        this.fifths = fifths;
        this.notes = List.copyOf(notes);
        this.barCount = bars;
        this.lowest = low;
        this.highest = high;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public int tempoBpm() {
        return tempoBpm;
    }

    public int fifths() {
        return fifths;
    }

    public List<ExerciseNote> notes() {
        return notes;
    }

    public int noteCount() {
        return notes.size();
    }

    public int barCount() {
        return barCount;
    }

    public WrittenPitch lowest() {
        return lowest;
    }

    public WrittenPitch highest() {
        return highest;
    }

    /** Written range, e.g. {@code C4–C5}. */
    public String rangeLabel() {
        return lowest.displayName() + "\u2013" + highest.displayName();
    }

    /** Level title without lookup sugar; used by the library preview. */
    public String summaryLine() {
        return rangeLabel() + "  \u00B7  \u2669 = " + tempoBpm + "  \u00B7  "
                + barCount + " bars  \u00B7  " + noteCount() + " notes";
    }
}
