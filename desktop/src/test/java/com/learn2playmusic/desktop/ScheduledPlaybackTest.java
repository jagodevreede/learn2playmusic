package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduledPlaybackTest {

    private static final MusicElement ELEMENT = com.sheetmusic4j.core.model.Rest.builder()
            .duration(new com.sheetmusic4j.core.model.Duration(1, 1))
            .build();

    /** Sheet-view stand-in that records highlights without a JavaFX toolkit. */
    private static class FakeSheetView implements PlaybackSheetView {
        final Map<MusicElement, Color> highlights = new LinkedHashMap<>();
        final List<NoteAnchor> anchors = List.of(
                new NoteAnchor(ELEMENT, 0, 0, 1, 0.0, 1.0, 0, 0, 0, 0));

        @Override public List<NoteAnchor> getSoundingAnchors() { return anchors; }
        @Override public boolean hasHighlight(MusicElement element) { return highlights.containsKey(element); }
        @Override public void highlight(MusicElement element, Color color) { highlights.put(element, color); }
        @Override public void clearHighlight(MusicElement element) { highlights.remove(element); }
        @Override public void clearAllHighlights() { highlights.clear(); }
        @Override public void setCursorQuarters(double quarters) { }
        @Override public void scrollToQuarters(double quarters) { }
    }

    private static Note noteAtBeatOne() {
        return new Note(60, 440.0, 0, 1, false, 1, "quarter", "C", 0, 4);
    }

    @Test
    void easyModeDoesNotMarkNotesOnMetronomeBeats() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne()), 1, 120, view, 0);
        playback.start();

        playback.onBeat(1, false);

        assertTrue(view.highlights.isEmpty(),
                "Easy mode must not highlight notes according to the metronome");
    }

    @Test
    void timedModesStillMarkNotesOnMetronomeBeats() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne()), 1, 120, view, 0);
        playback.start();

        playback.onBeat(1, true);

        assertEquals(1, view.highlights.size(),
                "Medium/Hard should still show beat-driven note markers");
    }
}
