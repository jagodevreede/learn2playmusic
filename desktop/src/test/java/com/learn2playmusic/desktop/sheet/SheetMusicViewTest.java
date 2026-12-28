package com.learn2playmusic.desktop.sheet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SheetMusicViewTest {

    @Test
    void noScrollWhenSheetFitsTheViewport() {
        assertEquals(0.0, SheetMusicView.targetVvalue(400, 600, 600), 1e-9);
        assertEquals(0.0, SheetMusicView.targetVvalue(100, 500, 600), 1e-9);
    }

    @Test
    void detectedNotePositionsOnTheStaffByDiatonicStep() {
        // Each diatonic step is half a staff gap; higher pitches move up.
        assertEquals(142.0, SheetMusicView.detectedNoteY(152.0, 29, 31, 10.0), 1e-9);
        assertEquals(157.0, SheetMusicView.detectedNoteY(152.0, 29, 28, 10.0), 1e-9);
        assertEquals(152.0, SheetMusicView.detectedNoteY(152.0, 29, 29, 10.0), 1e-9);
    }

    @Test
    void concertPitchIsConvertedToWrittenPitch() {
        // Baritone sax score transpose is -21 semitones (written C4 sounds Eb2).
        assertEquals(63, SheetMusicView.writtenMidiFromConcert(42, -21.0));
        assertEquals(60, SheetMusicView.writtenMidiFromConcert(60, 0.0));
    }

    @Test
    void detectedNoteCanvasIncludesHorizontalPadding() {
        assertEquals(70.0, SheetMusicView.detectedNoteCanvasWidth(35.0, 0.0, 35.0));
    }

    @Test
    void scrollsDownAsTheCursorMovesThroughTheScore() {
        double contentHeight = 2000;
        double viewportHeight = 600;

        assertEquals(0.0, SheetMusicView.targetVvalue(100, contentHeight, viewportHeight), 1e-9);
        double middle = SheetMusicView.targetVvalue(1000, contentHeight, viewportHeight);
        assertTrue(middle > 0.0 && middle < 1.0, "middle of the score should be partially scrolled");
        assertEquals(1.0, SheetMusicView.targetVvalue(1900, contentHeight, viewportHeight), 1e-9);

        assertTrue(SheetMusicView.targetVvalue(800, contentHeight, viewportHeight)
                <= SheetMusicView.targetVvalue(1200, contentHeight, viewportHeight),
                "scrolling should only move downwards as playback advances");
    }
}
