package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.core.music.PitchMath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TransposingInstrumentTest {

    @Test
    void writtenCIsSoundedAtTheExpectedConcertPitch() {
        // Written C4 (MIDI 60) sounds at these concert pitches per instrument.
        assertEquals("C4", TransposingInstrument.BARITONE_SAX.displayNoteName(39)); // Eb2
        assertEquals("C4", TransposingInstrument.ALTO_SAX.displayNoteName(51));     // Eb3
        assertEquals("C4", TransposingInstrument.TENOR_SAX.displayNoteName(46));    // Bb2
        assertEquals("C4", TransposingInstrument.SOPRANO_SAX.displayNoteName(58));  // Bb3
        assertEquals("C4", TransposingInstrument.CLARINET.displayNoteName(58));     // Bb3
        assertEquals("C4", TransposingInstrument.TRUMPET.displayNoteName(58));      // Bb3
        assertEquals("C4", TransposingInstrument.HORN.displayNoteName(53));         // F3
        assertEquals("C4", TransposingInstrument.CONCERT.displayNoteName(60));      // C4
    }

    @Test
    void baritoneDisplayMatchesTheFixtureTransposition() {
        // "the b on sax" is written A4-B4 and sounds C3-D3 on baritone sax.
        assertEquals("A4", TransposingInstrument.BARITONE_SAX.displayNoteName(48));
        assertEquals("B4", TransposingInstrument.BARITONE_SAX.displayNoteName(50));
    }

    @Test
    void transpositionAmountsAndDefaultAreAsExpected() {
        assertEquals(TransposingInstrument.BARITONE_SAX, TransposingInstrument.DEFAULT);
        assertEquals(21, TransposingInstrument.BARITONE_SAX.semitonesDown());
        assertEquals(9, TransposingInstrument.ALTO_SAX.semitonesDown());
        assertEquals(14, TransposingInstrument.TENOR_SAX.semitonesDown());
        assertEquals(2, TransposingInstrument.SOPRANO_SAX.semitonesDown());
        assertEquals(7, TransposingInstrument.HORN.semitonesDown());
        assertEquals(0, TransposingInstrument.CONCERT.semitonesDown());
    }

    @Test
    void keysMatchTheSettingsSpelling() {
        assertEquals("baritone-sax", TransposingInstrument.BARITONE_SAX.key());
        assertEquals("alto-sax", TransposingInstrument.ALTO_SAX.key());
        assertEquals("concert", TransposingInstrument.CONCERT.key());
        assertEquals(60, TransposingInstrument.BARITONE_SAX.writtenMidi(39));
    }

    @Test
    void playableRangeUsesSoundingPitchAndLeavesConcertPitchUnrestricted() {
        assertTrue(TransposingInstrument.BARITONE_SAX.canPlaySoundingMidi(36)); // C2 (written A3)
        assertFalse(TransposingInstrument.BARITONE_SAX.canPlaySoundingMidi(35)); // below written A3
        assertTrue(TransposingInstrument.BARITONE_SAX.canPlaySoundingMidi(69)); // A4
        assertFalse(TransposingInstrument.BARITONE_SAX.canPlaySoundingMidi(70)); // above A4
        assertTrue(TransposingInstrument.BARITONE_SAX
                .canPlaySoundingFrequency(PitchMath.midiToFrequency(48))); // C3

        assertTrue(TransposingInstrument.ALTO_SAX.canPlaySoundingMidi(60)); // C4
        assertFalse(TransposingInstrument.ALTO_SAX.canPlaySoundingMidi(48)); // C3

        assertTrue(TransposingInstrument.CONCERT.canPlaySoundingMidi(24));
        assertTrue(TransposingInstrument.CONCERT.canPlaySoundingFrequency(5.0));
        assertFalse(TransposingInstrument.BARITONE_SAX
                .canPlaySoundingFrequency(Double.NaN));
    }

    @Test
    void primaVistaWrittenLowestNotesMatchTheInstruments() {
        assertEquals(57, TransposingInstrument.BARITONE_SAX.lowestPlayableWrittenMidi()); // A3
        assertEquals(58, TransposingInstrument.TENOR_SAX.lowestPlayableWrittenMidi());   // Bb3
        assertEquals(58, TransposingInstrument.ALTO_SAX.lowestPlayableWrittenMidi());    // Bb3
    }
}
