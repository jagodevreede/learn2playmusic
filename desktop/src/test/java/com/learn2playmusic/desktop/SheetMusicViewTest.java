package com.learn2playmusic.desktop;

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
