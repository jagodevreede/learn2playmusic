package com.learn2playmusic.desktop.playback;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.desktop.sheet.PlaybackSheetView;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduledPlaybackTest {

    private static final MusicElement ELEMENT = com.sheetmusic4j.core.model.Rest.builder()
            .duration(new com.sheetmusic4j.core.model.Duration(1, 1))
            .build();

    /** Sheet-view stand-in that records highlights without a JavaFX toolkit. */
    private static class FakeSheetView implements PlaybackSheetView {
        final Map<MusicElement, Color> highlights = new LinkedHashMap<>();
        double cursorQuarters = -1;
        final List<NoteAnchor> anchors = List.of(
                new NoteAnchor(ELEMENT, 0, 0, 1, 0.0, 1.0, 0, 0, 0, 0));

        @Override public List<NoteAnchor> getSoundingAnchors() { return anchors; }
        @Override public boolean hasHighlight(MusicElement element) { return highlights.containsKey(element); }
        @Override public void highlight(MusicElement element, Color color) { highlights.put(element, color); }
        @Override public void clearHighlight(MusicElement element) { highlights.remove(element); }
        @Override public void clearAllHighlights() { highlights.clear(); }
        @Override public void setCursorQuarters(double quarters) { cursorQuarters = quarters; }
        @Override public void scrollToQuarters(double quarters) { }
    }

    private static Note noteAtBeatOne() {
        return new Note(60, 440.0, 0, 1, false, 1, "quarter", "C", 0, 4);
    }

    @Test
    void easyModeDoesNotMarkNotesOnMetronomeBeats() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne()), 1, view, 0);
        playback.start();

        playback.onBeat(false);

        assertTrue(view.highlights.isEmpty(),
                "Easy mode must not highlight notes according to the metronome");
        assertEquals(0.0, view.cursorQuarters,
                "Easy mode must not move the cursor on metronome beats");
    }

    @Test
    void timedModesStillMarkNotesOnMetronomeBeats() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne()), 1, view, 0);
        playback.start();

        playback.onBeat(true);

        assertEquals(1, view.highlights.size(),
                "Medium/Hard should still show beat-driven note markers");
        assertEquals(1.0, view.cursorQuarters,
                "Medium/Hard should still advance the cursor on beats");
    }

    @Test
    void easyCursorStaysPutUntilNotesArePlayed() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne(),
                        new Note(62, 587.33, 1, 2, false, 1, "quarter", "D", 0, 4)),
                1, view, 0);
        playback.setCursorFollowsPlayedNotes(true);
        playback.start();

        playback.onBeat(false);
        playback.onBeat(false);
        assertEquals(0.0, view.cursorQuarters,
                "cursor must stay on the first note while beats pass");

        playback.onNotePlayed(0);
        assertEquals(1.0, view.cursorQuarters,
                "playing the first note steps the cursor past it");

        playback.onNotePlayed(1);
        assertEquals(2.0, view.cursorQuarters,
                "playing the second note steps the cursor past it");
    }

    @Test
    void playedNotesDoNotMoveBeatDrivenCursor() {
        FakeSheetView view = new FakeSheetView();
        ScheduledPlayback playback = new ScheduledPlayback(
                List.of(noteAtBeatOne()), 1, view, 0);
        playback.start();

        playback.onNotePlayed(0);

        assertEquals(0.0, view.cursorQuarters,
                "without cursor-follows-notes, played notes must not move the cursor");
    }
}
