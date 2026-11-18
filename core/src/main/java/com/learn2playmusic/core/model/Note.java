package com.learn2playmusic.core.model;

/**
 * A single note (or rest) extracted from a MusicXML score.
 * <p>
 * Times are stored as absolute tick positions in the score's own "divisions"
 * (see {@link Score#getDivisions()} for the ticks-per-quarter-note ratio).
 * Use {@link #getFrequency()} for the sounding pitch, or {@link #getMidiNote()} for
 * a machine-friendly representation.
 */
public class Note {

    /** MIDI note number (e.g. 60 = C4). For rests this is -1. */
    public final int midiNote;

    /** Sounding frequency in Hz (0 for rests). */
    public final double frequency;

    /** Absolute start position in ticks from the beginning of the piece. */
    public final int startTick;

    /** Absolute end position in ticks (startTick + durationTicks). */
    public final int endTick;

    /** Duration in ticks (endTick - startTick). */
    public final int durationTicks;

    /** True when this is a rest (no pitch). */
    public final boolean isRest;

    /** Voice number this note belongs to (MusicXML `voice`). */
    public final int voice;

    /** Note type name (e.g. "quarter", "eighth", "sixteenth"), or empty for rests. */
    public final String type;

    /** Original step letter (e.g. "D"), or empty for rests. */
    public final String step;

    /** Alteration (+1 = sharp, -1 = flat, 0 = natural), or 0 for rests. */
    public final int alter;

    /** Octave (MusicXML octave number), or -1 for rests. */
    public final int octave;

    public Note(int midiNote, double frequency,
                int startTick, int endTick,
                boolean isRest,
                int voice, String type,
                String step, int alter, int octave) {
        this.midiNote = midiNote;
        this.frequency = frequency;
        this.startTick = startTick;
        this.endTick = endTick;
        this.durationTicks = Math.max(0, endTick - startTick);
        this.isRest = isRest;
        this.voice = voice;
        this.type = type;
        this.step = step;
        this.alter = alter;
        this.octave = octave;
    }

    public double getFrequency() {
        return frequency;
    }

    public int getMidiNote() {
        return midiNote;
    }

    @Override
    public String toString() {
        if (isRest) {
            return "Rest (" + durationTicks + " ticks)";
        }
        String accidental = alter == 1 ? "#" : alter == -1 ? "b" : "";
        return step + accidental + octave
                + " midi=" + midiNote
                + " start=" + startTick
                + " dur=" + durationTicks
                + " type=" + type
                + " freq=" + String.format("%.2f", frequency);
    }
}