package com.learn2playmusic.desktop;

import java.util.Locale;

/**
 * A (possibly transposing) instrument as far as the tuner display is
 * concerned. The tuner detects the sounding (concert) pitch; for a
 * transposing instrument the player thinks in written notes, so the
 * display transposes the concert pitch back up by the instrument's
 * transposition.
 *
 * <p>{@code semitonesDown} is how far the sounding pitch sits below the
 * written pitch. The baritone saxophone (in Eb) sounds an octave plus a
 * major sixth below what is written, hence 21 — written C4 sounds Eb2.
 */
public enum TransposingInstrument {

    BARITONE_SAX("Baritone Saxophone (Eb)", 21),
    ALTO_SAX("Alto Saxophone (Eb)", 9),
    TENOR_SAX("Tenor Saxophone (Bb)", 14),
    SOPRANO_SAX("Soprano Saxophone (Bb)", 2),
    CLARINET("Clarinet (Bb)", 2),
    TRUMPET("Trumpet (Bb)", 2),
    HORN("French Horn (F)", 7),
    CONCERT("Concert Pitch", 0);

    /** Shown by default (the baritone saxophone). */
    public static final TransposingInstrument DEFAULT = BARITONE_SAX;

    private static final String[] NOTE_NAMES = {
            "C", "C\u266F", "D", "D\u266F", "E", "F",
            "F\u266F", "G", "G\u266F", "A", "A\u266F", "B"
    };

    private final String displayName;
    private final int semitonesDown;

    TransposingInstrument(String displayName, int semitonesDown) {
        this.displayName = displayName;
        this.semitonesDown = semitonesDown;
    }

    public String displayName() {
        return displayName;
    }

    /** Semitones the sounding pitch sits below the written pitch. */
    public int semitonesDown() {
        return semitonesDown;
    }

    /** Settings/CLI key, e.g. {@code "baritone-sax"}. */
    public String key() {
        return name().replace('_', '-').toLowerCase(Locale.ROOT);
    }

    /** The written MIDI note corresponding to a sounding (concert) MIDI note. */
    public int writtenMidi(int concertMidi) {
        return concertMidi + semitonesDown;
    }

    /** Written note name (with octave) for a sounding (concert) MIDI note. */
    public String displayNoteName(int concertMidi) {
        int written = writtenMidi(concertMidi);
        return NOTE_NAMES[Math.floorMod(written, NOTE_NAMES.length)]
                + (Math.floorDiv(written, 12) - 1);
    }
}
