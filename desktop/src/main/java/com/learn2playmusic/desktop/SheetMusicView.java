package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.core.model.Score;
import com.sheetmusic4j.core.io.ScoreFile;
import com.sheetmusic4j.engraving.layout.CursorPlacement;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import com.sheetmusic4j.engraving.layout.PlaybackTimeline;
import com.sheetmusic4j.fxviewer.SheetView;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.ScrollPane;
import javafx.util.Duration;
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
public class SheetMusicView implements PlaybackSheetView {

    /** Keep the played note this far down the visible area (leaves room to read ahead). */
    private static final double FOLLOW_POSITION = 0.35;
    private static final double SCROLL_DURATION_MS = 180;

    private final SheetView sheetView = new SheetView();
    private final ScrollPane scrollPane = new ScrollPane();
    private Timeline scrollAnimation;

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

        // SheetView only paints a sliding canvas window (max 8000px tall), so it
        // needs to know which slice of the score the ScrollPane is showing.
        scrollPane.vvalueProperty().addListener((obs, oldV, newV) -> syncViewport());
        scrollPane.viewportBoundsProperty().addListener((obs, oldB, newB) -> syncViewport());
        sheetView.heightProperty().addListener((obs, oldH, newH) -> syncViewport());
        sheetView.zoomProperty().addListener((obs, oldZ, newZ) -> syncViewport());
    }

    /** Align SheetView's internal canvas window with the visible scroll area. */
    private void syncViewport() {
        double viewportHeight = scrollPane.getViewportBounds().getHeight();
        if (viewportHeight <= 0) return;
        double contentHeight = Math.max(1, sheetView.getHeight());
        double range = scrollPane.getVmax() - scrollPane.getVmin();
        double fraction = range > 0
                ? (scrollPane.getVvalue() - scrollPane.getVmin()) / range : 0;
        double maxOffset = Math.max(0, contentHeight - viewportHeight);
        sheetView.setViewportTop(clamp(fraction * maxOffset, 0, maxOffset));
        sheetView.setViewportHeight(Math.min(viewportHeight, contentHeight));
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

    /**
     * Scroll the sheet so the given playback position stays in view. Called on
     * every beat of a play-through; does nothing when the whole sheet already
     * fits on screen.
     */
    public void scrollToQuarters(double quarters) {
        // Defer one pulse: a freshly loaded score gets its preferred height here.
        Platform.runLater(() -> {
            PlaybackTimeline timeline = sheetView.getTimeline();
            double viewportHeight = scrollPane.getViewportBounds().getHeight();
            if (timeline == null || viewportHeight <= 0) return;

            double contentY = contentYAt(timeline, quarters);
            double contentHeight = sheetView.getHeight();
            double target = targetVvalue(contentY, contentHeight, viewportHeight);
            if (Math.abs(scrollPane.getVvalue() - target) < 0.005) return;

            if (scrollAnimation != null) scrollAnimation.stop();
            scrollAnimation = new Timeline(new KeyFrame(
                    Duration.millis(SCROLL_DURATION_MS),
                    new KeyValue(scrollPane.vvalueProperty(), target, Interpolator.EASE_BOTH)));
            scrollAnimation.play();
        });
    }

    /** Layout-to-content Y of the cursor at the given musical time. */
    private double contentYAt(PlaybackTimeline timeline, double quarters) {
        double zoom = Math.max(sheetView.getZoom(), 0.01);
        CursorPlacement placement = timeline.cursorAt(quarters);
        if (placement != null) {
            return (placement.top() + placement.bottom()) / 2.0 * zoom;
        }
        NoteAnchor nearest = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (NoteAnchor anchor : timeline.soundingAnchors()) {
            double distance = Math.abs(anchor.onsetQuarters() - quarters);
            if (distance < bestDistance) {
                bestDistance = distance;
                nearest = anchor;
            }
        }
        return nearest == null ? 0 : (nearest.y() + nearest.height() / 2.0) * zoom;
    }

    /** Scroll value that puts {@code contentY} at {@link #FOLLOW_POSITION} of the view. */
    static double targetVvalue(double contentY, double contentHeight, double viewportHeight) {
        double maxOffset = contentHeight - viewportHeight;
        if (maxOffset <= 0) return 0;
        double top = clamp(contentY - viewportHeight * FOLLOW_POSITION, 0, maxOffset);
        return clamp(top / maxOffset, 0, 1);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(value, max));
    }
}