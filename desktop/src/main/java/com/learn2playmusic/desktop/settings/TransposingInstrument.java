package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.core.music.PitchMath;
import java.util.Locale;

/**
 * A (possibly transposing) selected instrument. The tuner detects the sounding
 * (concert) pitch; for a transposing instrument the display transposes it back
 * to written pitch. The instrument's usual written range also filters mic
 * detections that it could not produce.
 *
 * <p>{@code semitonesDown} is how far the sounding pitch sits below the
 * written pitch. The baritone saxophone (in Eb) sounds an octave plus a
 * major sixth below what is written, hence 21 — written C4 sounds Eb2.
 */
public enum TransposingInstrument {

    BARITONE_SAX("Baritone Saxophone (Eb)", 21, 57, 90), // written A3-F#6 (low A key)
    ALTO_SAX("Alto Saxophone (Eb)", 9, 58, 90),          // written Bb3-F#6
    TENOR_SAX("Tenor Saxophone (Bb)", 14, 58, 90),       // written Bb3-F#6
    SOPRANO_SAX("Soprano Saxophone (Bb)", 2, 58, 90),    // written Bb3-F#6
    CLARINET("Clarinet (Bb)", 2, 52, 96),                // written E3-C7
    TRUMPET("Trumpet (Bb)", 2, 54, 86),                  // written F#3-D6
    HORN("French Horn (F)", 7, 41, 84),                  // written F2-C6
    CONCERT("Concert Pitch", 0, -1, -1);

    /** Shown by default (the baritone saxophone). */
    public static final TransposingInstrument DEFAULT = BARITONE_SAX;

    private static final String[] NOTE_NAMES = {
            "C", "C\u266F", "D", "D\u266F", "E", "F",
            "F\u266F", "G", "G\u266F", "A", "A\u266F", "B"
    };

    private final String displayName;
    private final int semitonesDown;
    /** Typical written MIDI range, inclusive; negative means no instrument range. */
    private final int lowestWrittenMidi;
    private final int highestWrittenMidi;

    TransposingInstrument(String displayName, int semitonesDown,
                          int lowestWrittenMidi, int highestWrittenMidi) {
        this.displayName = displayName;
        this.semitonesDown = semitonesDown;
        this.lowestWrittenMidi = lowestWrittenMidi;
        this.highestWrittenMidi = highestWrittenMidi;
    }

    public String displayName() {
        return displayName;
    }

    /** Semitones the sounding pitch sits below the written pitch. */
    public int semitonesDown() {
        return semitonesDown;
    }

    /** Lowest written MIDI note for Prima Vista range selectors (Concert Pitch gets a fallback). */
    public int lowestPlayableWrittenMidi() {
        return lowestWrittenMidi >= 0
                ? lowestWrittenMidi
                : com.learn2playmusic.core.exercise.PrimaVistaRange.CONCERT_FALLBACK_LOW_MIDI;
    }

    /** Highest written MIDI note for Prima Vista range selectors (Concert Pitch gets a fallback). */
    public int highestPlayableWrittenMidi() {
        return lowestWrittenMidi >= 0
                ? highestWrittenMidi
                : com.learn2playmusic.core.exercise.PrimaVistaRange.CONCERT_FALLBACK_HIGH_MIDI;
    }

    /** Settings/CLI key, e.g. {@code "baritone-sax"}. */
    public String key() {
        return name().replace('_', '-').toLowerCase(Locale.ROOT);
    }

    /** The written MIDI note corresponding to a sounding (concert) MIDI note. */
    public int writtenMidi(int concertMidi) {
        return concertMidi + semitonesDown;
    }

    /**
     * Whether a detected sounding pitch is within this instrument's typical
     * playable range. The limits are stored as written notes and converted
     * using this instrument's transposition. Concert Pitch has no range gate.
     */
    public boolean canPlaySoundingFrequency(double frequencyHz) {
        if (!Double.isFinite(frequencyHz) || frequencyHz <= 0) return false;
        if (lowestWrittenMidi < 0) return true;
        return canPlaySoundingMidi(PitchMath.frequencyToNearestMidi(frequencyHz));
    }

    /** Whether a sounding MIDI note falls within this instrument's typical range. */
    public boolean canPlaySoundingMidi(int concertMidi) {
        if (concertMidi < 0) return false;
        if (lowestWrittenMidi < 0) return true;
        int written = writtenMidi(concertMidi);
        return written >= lowestWrittenMidi && written <= highestWrittenMidi;
    }

    /** Written note name (with octave) for a sounding (concert) MIDI note. */
    public String displayNoteName(int concertMidi) {
        int written = writtenMidi(concertMidi);
        return NOTE_NAMES[Math.floorMod(written, NOTE_NAMES.length)]
                + (Math.floorDiv(written, 12) - 1);
    }
}
