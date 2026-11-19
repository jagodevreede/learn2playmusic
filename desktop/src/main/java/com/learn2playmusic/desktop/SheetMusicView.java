package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.core.model.Score;
import com.sheetmusic4j.core.io.ScoreFile;
import com.sheetmusic4j.fxviewer.SheetView;

import javafx.scene.control.ScrollPane;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders a MusicXML score using Sheetmusic4J's {@link SheetView}.
 * <p>
 * The SheetView is a JavaFX {@link javafx.scene.layout.Region} that draws the notation
 * onto its internal canvas and exposes playback-timeline + note-highlight APIs for the
 * game loop.
 */
public class SheetMusicView {

    private final SheetView sheetView = new SheetView();
    private final ScrollPane scrollPane = new ScrollPane();

    public SheetMusicView() {
        sheetView.setZoom(1.0);
        sheetView.cursorVisibleProperty().set(true);
        sheetView.cursorColorProperty().set(javafx.scene.paint.Color.RED);

        // Keep the page white as in the current app (the reference mockup is
        // dark, but the white page is intentional here).
        sheetView.pageColorProperty().set(javafx.scene.paint.Color.WHITE);
        sheetView.inkColorProperty().set(javafx.scene.paint.Color.BLACK);

        // TODO: add a "Dark sheet" setting that flips pageColor/inkColor for
        //       dark rooms; the Settings panel already has a placeholder row.
        scrollPane.setContent(sheetView);
    }

    /** Loads and displays the score at the given path. */
    public void load(Path path) {
        load(path, null, Double.NaN);
    }

    /**
     * Loads a score, cleaning up problematic MuseScore directions and engraving
     * a visible tempo mark so the displayed page matches the app header.
     */
    public void load(Path path, String title, double tempoBpm) {
        Path source = path;
        try {
            source = MusicXmlPreprocessor.prepare(path, title, tempoBpm);
        } catch (Exception e) {
            System.err.println("Could not pre-process score, loading original: " + e.getMessage());
        }
        Score score = ScoreFile.load(source);
        sheetView.setScore(score);
    }

    public SheetView getSheetView() {
        return sheetView;
    }

    /** Sets the zoom factor for the sheet music display. */
    public void setZoom(double zoom) {
        sheetView.setZoom(zoom);
    }

    /** Returns the current zoom factor of the sheet music display. */
    public double getZoom() {
        return sheetView.getZoom();
    }

    /** Sets the engraving system width of the SheetView. */
    public void setSystemWidth(double width) {
        sheetView.setSystemWidth(width);
    }

    public ScrollPane getScrollPane() {
        return scrollPane;
    }

    /** Highlights the given music element (note/rest) with the specified color. */
    public void highlight(MusicElement element, javafx.scene.paint.Color color) {
        sheetView.noteHighlights().put(element, color);
    }

    /** Removes any highlight for the given element. */
    public void clearHighlight(MusicElement element) {
        sheetView.noteHighlights().remove(element);
    }

    /** True if the element already has a highlight (e.g. a scored green/red note). */
    public boolean hasHighlight(MusicElement element) {
        return sheetView.noteHighlights().containsKey(element);
    }

    /**
     * Maps our scoring notes to the engraved sheet elements by onset position.
     * Returns one entry per note (null when no anchor is found, e.g. for rests).
     */
    public List<MusicElement> mapNotesToElements(List<Note> notes, int divisions) {
        Map<Long, List<com.sheetmusic4j.engraving.layout.NoteAnchor>> byOnset = new LinkedHashMap<>();
        for (com.sheetmusic4j.engraving.layout.NoteAnchor anchor : getSoundingAnchors()) {
            byOnset.computeIfAbsent(Math.round(anchor.onsetQuarters() * 100.0),
                    key -> new ArrayList<>()).add(anchor);
        }

        List<MusicElement> elements = new ArrayList<>();
        for (Note note : notes) {
            if (note.midiNote < 0) {
                elements.add(null);  // rest: nothing to color
                continue;
            }
            long key = Math.round(note.startTick / (double) divisions * 100.0);
            List<com.sheetmusic4j.engraving.layout.NoteAnchor> bucket = byOnset.get(key);
            elements.add(bucket == null || bucket.isEmpty()
                    ? null : bucket.remove(0).elementRef());
        }
        return elements;
    }

    /** Clears all highlights. */
    public void clearAllHighlights() {
        sheetView.noteHighlights().clear();
    }

    /** Sets the playback cursor position (in quarter-note units). */
    public void setCursorQuarters(double quarters) {
        sheetView.cursorTimeProperty().set(quarters);
    }

    /** Returns the sheetmusic4j playback timeline for the loaded score. */
    public com.sheetmusic4j.engraving.layout.PlaybackTimeline getTimeline() {
        return sheetView.getTimeline();
    }

    /** Returns all sounding note anchors (notes with pitch) in score order. */
    public List<com.sheetmusic4j.engraving.layout.NoteAnchor> getSoundingAnchors() {
        return sheetView.getTimeline().soundingAnchors();
    }
}