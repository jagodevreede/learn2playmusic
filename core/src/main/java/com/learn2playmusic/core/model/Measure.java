package com.learn2playmusic.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a single measure in the score.
 * Measures are numbered (starting at 1) and contain notes with absolute tick positions.
 */
public class Measure {
    private final int number;
    private final List<Note> notes;

    public Measure(int number, List<Note> notes) {
        this.number = number;
        this.notes = new ArrayList<>(notes);
    }

    public int getNumber() {
        return number;
    }

    public List<Note> getNotes() {
        return notes;
    }

    @Override
    public String toString() {
        return "Measure " + number + " (" + notes.size() + " notes)";
    }
}