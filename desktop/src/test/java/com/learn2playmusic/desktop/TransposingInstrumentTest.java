package com.learn2playmusic.desktop;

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
}
