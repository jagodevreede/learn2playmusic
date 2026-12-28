package com.learn2playmusic.desktop.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoteStartControlTest {

    @Test
    void noteStartScaleMapsMillisecondsAcrossTheSlider() {
        assertEquals(0.0, NoteStartControl.noteStartFraction(20), 1e-9);
        assertEquals(1.0, NoteStartControl.noteStartFraction(250), 1e-9);
        assertEquals(0.5, NoteStartControl.noteStartFraction(135), 1e-9);
        assertEquals(0.0, NoteStartControl.noteStartFraction(5), 1e-9);
        assertEquals(1.0, NoteStartControl.noteStartFraction(999), 1e-9);
    }

    @Test
    void noteStartSliderQuantisesToWholeMilliseconds() {
        assertEquals(20, NoteStartControl.quantizeNoteStartMs(19.2));
        assertEquals(50, NoteStartControl.quantizeNoteStartMs(50.4));
        assertEquals(51, NoteStartControl.quantizeNoteStartMs(50.6));
        assertEquals(250, NoteStartControl.quantizeNoteStartMs(300.0));
        assertEquals(50, NoteStartControl.quantizeNoteStartMs(Double.NaN));
    }

    @Test
    void noteStartReadoutShowsEquivalentNoteValueAt120Bpm() {
        assertEquals("1/128", NoteStartControl.noteValueAt120Bpm(20));
        assertEquals("1/64", NoteStartControl.noteValueAt120Bpm(31));
        assertEquals("1/32", NoteStartControl.noteValueAt120Bpm(50));
        assertEquals("1/32", NoteStartControl.noteValueAt120Bpm(63));
        assertEquals("1/16", NoteStartControl.noteValueAt120Bpm(125));
        assertEquals("1/8", NoteStartControl.noteValueAt120Bpm(250));
        assertEquals("Note start: 50 ms \u00B7 \u2248 1/32 note at 120 BPM",
                NoteStartControl.formatNoteStart(50));
    }
}
