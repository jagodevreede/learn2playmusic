package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Steps through notes in sync with the metronome.
 * <p>
 * On each beat, this class highlights the notes that should be played on that
 * beat, advances the playback cursor, and provides callback hooks for scoring.
 * Notes are grouped by their start-tick position: a note starting at tick N
 * is stepped to on beat (N / divisions + 1).
 * <p>
 * Highlighting uses the sheetmusic4j {@link NoteAnchor} elements from the
 * rendered timeline, matched to our expected notes by onset position.
 */
public class ScheduledPlayback {

    private final List<Note> expectedNotes;
    private final int divisions;
    private final PlaybackSheetView sheetMusicView;
    private final double tempoBpm;

    private final int barsBefore;   // count-in bars (0 = none)
    private final int beatsPerBar;  // beats per bar (default 4)

    private volatile boolean running = false;
    private int currentNoteIndex = 0;

    /** Highlights owned by the play-through cursor (never overwrites scored colors). */
    private final Set<MusicElement> playbackHighlights = new HashSet<>();

    // Count-down state
    private volatile int countdownBeat = 0;   // current beat within count-down (1-based)
    private volatile boolean countdownDone = false;
    private volatile int playbackBeat = 0;    // beats elapsed since stepping began (1-based)

    public ScheduledPlayback(List<Note> expectedNotes, int divisions,
                             double tempoBpm, PlaybackSheetView sheetMusicView,
                             int barsBefore) {
        this.expectedNotes = new ArrayList<>(expectedNotes);
        this.divisions = divisions;
        this.tempoBpm = tempoBpm;
        this.sheetMusicView = sheetMusicView;
        this.barsBefore = Math.max(0, barsBefore);
        this.beatsPerBar = 4;
    }

    /** Start stepping on the metronome's beat listener. */
    public void start() {
        this.running = true;
        this.currentNoteIndex = 0;
        this.countdownBeat = 0;
        this.countdownDone = barsBefore == 0;
        this.playbackBeat = 0;
        playbackHighlights.clear();
        sheetMusicView.clearAllHighlights();
        sheetMusicView.setCursorQuarters(0);
        sheetMusicView.scrollToQuarters(0);  // start at the top of the score
    }

    /** Stop stepping and clear the play-through highlights/cursor. */
    public void stop() {
        this.running = false;
        clearPlaybackHighlights();
        sheetMusicView.setCursorQuarters(0);
        sheetMusicView.scrollToQuarters(0);  // return to the top
    }

    private void clearPlaybackHighlights() {
        for (MusicElement element : playbackHighlights) {
            sheetMusicView.clearHighlight(element);
        }
        playbackHighlights.clear();
    }

    /**
     * Give up ownership of a marker so a scored green/red color can take over
     * without being cleared on the next beat.
     */
    public void releaseHighlight(MusicElement element) {
        if (element != null && playbackHighlights.remove(element)) {
            sheetMusicView.clearHighlight(element);
        }
    }

    /**
     * Called by the metronome on every beat. Handles count-down then note stepping.
     *
     * @param highlightNotes whether to show the beat-driven "play this now" markers.
     *                       Easy mode passes false: timing is not judged there, so
     *                       a marker tied to the metronome would be misleading.
     */
    public void onBeat(int beatNumber, boolean highlightNotes) {
        if (!running) return;

        // ---- Count-down phase -------------------------------------------
        if (!countdownDone) {
            countdownBeat++;
            int totalCountdownBeats = barsBefore * beatsPerBar;
            if (countdownBeat >= totalCountdownBeats) {
                countdownDone = true;
                countdownBeat = 0;
                System.out.println("Count-down complete, starting to step through notes");
            }
            return;
        }

        // ---- Stepping phase ---------------------------------------------
        // Beat p covers ticks [((p-1)*divisions), p*divisions). Beat 1 of the
        // stepping phase is the metronome beat right after the count-in.
        playbackBeat++;
        int beatStartTick = (playbackBeat - 1) * divisions;
        int beatEndTick = playbackBeat * divisions;

        // Collect notes that start on this beat
        List<Note> notesThisBeat = new ArrayList<>();
        while (currentNoteIndex < expectedNotes.size()) {
            Note note = expectedNotes.get(currentNoteIndex);
            if (note.startTick < beatStartTick) {
                // Note already passed (shouldn't happen normally, but skip)
                currentNoteIndex++;
                continue;
            }
            if (note.startTick >= beatEndTick) {
                // Not yet due; stop here
                break;
            }
            notesThisBeat.add(note);
            currentNoteIndex++;
        }

        // The play-through marker is deliberately neutral: green/red are
        // reserved for per-note scoring feedback from PitchProcessorListener.
        // Clear only our own previous markers so scored colors survive.
        clearPlaybackHighlights();
        if (highlightNotes && !notesThisBeat.isEmpty()) {
            List<NoteAnchor> anchors = sheetMusicView.getSoundingAnchors();
            for (Note note : notesThisBeat) {
                double onsetQuarters = note.startTick / (double) divisions;
                for (NoteAnchor anchor : anchors) {
                    if (Math.abs(anchor.onsetQuarters() - onsetQuarters) < 0.01) {
                        MusicElement element = anchor.elementRef();
                        if (!sheetMusicView.hasHighlight(element)) {
                            sheetMusicView.highlight(element, Color.web("#e0ad4a"));
                            playbackHighlights.add(element);
                        }
                        break;
                    }
                }
            }
        }

        // Advance cursor to the end of the last note on this beat
        double maxEndQuarters = 0;
        for (Note note : notesThisBeat) {
            maxEndQuarters = Math.max(maxEndQuarters, note.endTick / (double) divisions);
        }
        if (maxEndQuarters > 0) {
            sheetMusicView.setCursorQuarters(maxEndQuarters);
            // Keep the played passage in view when the engraved sheet is taller
            // than the viewport (no-op when everything already fits).
            sheetMusicView.scrollToQuarters(maxEndQuarters);
        }

        if (!notesThisBeat.isEmpty()) {
            System.out.println("Beat " + beatNumber + ": stepping to " + notesThisBeat.size()
                    + " note(s), cursor at " + maxEndQuarters + " quarters");
        }
    }

    public boolean isRunning() {
        return running;
    }

    public int getCurrentNoteIndex() {
        return currentNoteIndex;
    }

    public boolean isCountingDown() {
        return running && !countdownDone;
    }

    public int getCountdownBeat() {
        return countdownBeat;
    }
}
