package com.learn2playmusic.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * The complete, parsed MusicXML score.
 * <p>
 * A {@link Score} holds:
 * <ul>
 *   <li>The {@code divisions} value (ticks per quarter note) used for all timing.</li>
 *   <li>A list of {@link Measure}s in performance order.</li>
 *   <li>An ordered, flattened list of all {@link Note}s with absolute tick positions.</li>
 *   <li>The detected tempo (beats per minute) — default 60.</li>
 * </ul>
 */
public class Score {
    private final int divisions; // ticks per quarter note
    private final List<Measure> measures;
    private final List<Note> notes; // flattened, sorted by startTick
    private final double tempoBpm;
    private final String title;
    /** Semitone transposition applied to written notes to get sounding pitches (e.g., baritone sax). */
    private final double transposeSemitones;

    public Score(int divisions, List<Measure> measures,
                 List<Note> notes, double tempoBpm, String title) {
        this.divisions = divisions;
        this.measures = new ArrayList<>(measures);
        this.notes = new ArrayList<>(notes);
        this.tempoBpm = tempoBpm;
        this.title = title;
        this.transposeSemitones = 0.0;
    }

    public Score(int divisions, List<Measure> measures,
                 List<Note> notes, double tempoBpm, String title, double transposeSemitones) {
        this.divisions = divisions;
        this.measures = new ArrayList<>(measures);
        this.notes = new ArrayList<>(notes);
        this.tempoBpm = tempoBpm;
        this.title = title;
        this.transposeSemitones = transposeSemitones;
    }

    public int getDivisions() {
        return divisions;
    }

    public double getTransposeSemitones() {
        return transposeSemitones;
    }

    public List<Measure> getMeasures() {
        return measures;
    }

    /** Returns notes sorted by startTick. Includes rests. */
    public List<Note> getNotes() {
        return notes;
    }

    public double getTempoBpm() {
        return tempoBpm;
    }

    public String getTitle() {
        return title;
    }

    @Override
    public String toString() {
        return "Score[" + title + "]" + " divisions=" + divisions
                + " measures=" + measures.size()
                + " notes=" + notes.size()
                + " tempo=" + tempoBpm + " bpm";
    }
}