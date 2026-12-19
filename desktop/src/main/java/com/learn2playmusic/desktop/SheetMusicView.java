package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.sheetmusic4j.core.model.Accidental;
import com.sheetmusic4j.core.model.Chord;
import com.sheetmusic4j.core.model.KeySignature;
import com.sheetmusic4j.core.model.Measure;
import com.sheetmusic4j.core.model.MusicElement;
import com.sheetmusic4j.core.model.Part;
import com.sheetmusic4j.core.model.Pitch;
import com.sheetmusic4j.core.model.Score;
import com.sheetmusic4j.core.io.ScoreFile;
import com.sheetmusic4j.engraving.glyph.Glyph;
import com.sheetmusic4j.engraving.glyph.GlyphMapper;
import com.sheetmusic4j.engraving.layout.CursorPlacement;
import com.sheetmusic4j.engraving.layout.LayoutResult;
import com.sheetmusic4j.engraving.layout.NoteAnchor;
import com.sheetmusic4j.engraving.layout.PlaybackTimeline;
import com.sheetmusic4j.engraving.layout.StaffLayout;
import com.sheetmusic4j.fxviewer.FxRenderSurface;
import com.sheetmusic4j.fxviewer.SheetView;
import com.sheetmusic4j.render.RenderColor;
import com.sheetmusic4j.render.ScorePainter;
import com.sheetmusic4j.render.SmuflGlyphs;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.util.Duration;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
    /** Overlay for detected pitches that are not in the engraved score. */
    private final Pane detectedNoteLayer = new Pane();
    private final List<DetectedNote> detectedNotes = new ArrayList<>();
    private Timeline scrollAnimation;

    public SheetMusicView() {
        sheetView.setZoom(1.0);
        sheetView.cursorVisibleProperty().set(true);
        sheetView.cursorColorProperty().set(javafx.scene.paint.Color.RED);

        // Keep the page white as in the current app (the reference mockup is
        // dark, but the white page is intentional here).
        sheetView.pageColorProperty().set(javafx.scene.paint.Color.WHITE);
        sheetView.inkColorProperty().set(javafx.scene.paint.Color.BLACK);

        // SheetView only exposes colors for existing score elements, so played
        // wrong notes are drawn in a transparent overlay stacked on top of it.
        // Both live in the scroll content, so the markers scroll with the sheet.
        detectedNoteLayer.setMouseTransparent(true);
        detectedNoteLayer.setPickOnBounds(false);
        StackPane content = new StackPane(sheetView, detectedNoteLayer);
        content.setAlignment(Pos.TOP_LEFT);
        sheetView.zoomProperty().addListener((obs, oldZoom, newZoom) ->
                Platform.runLater(this::rebuildDetectedNotes));
        sheetView.systemWidthProperty().addListener((obs, oldWidth, newWidth) ->
                Platform.runLater(this::rebuildDetectedNotes));

        // TODO: add a "Dark sheet" setting that flips pageColor/inkColor for
        //       dark rooms; the Settings panel already has a placeholder row.
        scrollPane.setContent(content);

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
        detectedNotes.clear();
        detectedNoteLayer.getChildren().clear();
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
    public void highlight(MusicElement element, Color color) {
        sheetView.noteHighlights().put(element, color);
    }

    /**
     * Draws the note that was actually detected at the expected note's score
     * slot, vertically positioned at the detected written pitch. Used when a
     * note is judged wrong: the expected score note turns gray and this red
     * notehead shows what was played instead.
     *
     * @param expectedElement     engraved element whose score note was judged
     * @param detectedWrittenMidi detected pitch in written (transposed) MIDI
     * @param color               color for the detected notehead
     */
    public void showDetectedNote(MusicElement expectedElement, int detectedWrittenMidi, Color color) {
        if (expectedElement == null) return;
        detectedNotes.removeIf(note -> note.expectedElement() == expectedElement);
        detectedNotes.add(new DetectedNote(expectedElement, detectedWrittenMidi, color));
        rebuildDetectedNotes();
    }

    /** Converts a concert (sounding) MIDI pitch into the written pitch of the score. */
    static int writtenMidiFromConcert(int concertMidi, double transposeSemitones) {
        return (int) Math.round(concertMidi - transposeSemitones);
    }

    /** Staff Y of a detected pitch, given the expected notehead's Y and their diatonic steps. */
    static double detectedNoteY(double expectedY, int expectedDiatonic,
                                int detectedDiatonic, double lineGap) {
        return expectedY - (detectedDiatonic - expectedDiatonic) * lineGap / 2.0;
    }

    private void rebuildDetectedNotes() {
        detectedNoteLayer.getChildren().clear();
        if (detectedNotes.isEmpty()) return;
        LayoutResult layout = sheetView.getLayout();
        if (layout == null) return;

        double zoom = Math.max(sheetView.getZoom(), 0.01);
        for (DetectedNote played : detectedNotes) {
            NoteAnchor anchor = findAnchor(layout, played.expectedElement());
            if (anchor == null) continue;
            Pitch expectedPitch = expectedPitch(played.expectedElement());
            if (expectedPitch == null) continue;

            KeySignature keySignature = keySignatureFor(played.expectedElement());
            Pitch detectedPitch = Pitch.fromMidiNumber(played.detectedWrittenMidi(), keySignature);
            StaffLayout staff = staffFor(layout, anchor);
            double lineGap = staff != null ? staff.lineGap() : 10.0;
            double staffTop = staff != null ? staff.y() : anchor.y() - 2.0 * lineGap;

            double y = detectedNoteY(anchor.y(),
                    expectedPitch.diatonicStepNumber(),
                    detectedPitch.diatonicStepNumber(), lineGap);
            double x = anchor.x();
            if (detectedPitch.diatonicStepNumber() == expectedPitch.diatonicStepNumber()) {
                // Same staff line/space (e.g. right pitch played out of tune):
                // sit beside the gray expected note so both remain visible.
                x += 1.5 * lineGap;
            }

            Node marker = createDetectedNoteNode(played.color(), x, y, staffTop,
                    lineGap, zoom, detectedPitch, keySignature);
            detectedNoteLayer.getChildren().add(marker);
        }
    }

    private static Node createDetectedNoteNode(Color color, double x, double y,
                                               double staffTop, double lineGap, double zoom,
                                               Pitch detectedPitch, KeySignature keySignature) {
        double gapPx = lineGap * zoom;
        double cx = x * zoom;
        double cy = y * zoom;
        double staffTopPx = staffTop * zoom;
        double staffBottomPx = staffTopPx + 4.0 * gapPx;

        List<Double> ledgerYs = new ArrayList<>();
        if (cy < staffTopPx) {
            for (double ly = staffTopPx - gapPx; ly >= cy - 0.25 * gapPx; ly -= gapPx) {
                ledgerYs.add(ly);
            }
        } else if (cy > staffBottomPx) {
            for (double ly = staffBottomPx + gapPx; ly <= cy + 0.25 * gapPx; ly += gapPx) {
                ledgerYs.add(ly);
            }
        }
        double minY = cy;
        double maxY = cy;
        for (double ly : ledgerYs) {
            minY = Math.min(minY, ly);
            maxY = Math.max(maxY, ly);
        }
        double padX = 3.5 * gapPx;
        double padY = 3.0 * gapPx;
        double left = cx - padX;
        double top = minY - padY;
        double width = Math.max(1.0, Math.ceil(cx + padY - left));
        double height = Math.max(1.0, Math.ceil(maxY + padY - top));

        Canvas canvas = new Canvas(width, height);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        FxRenderSurface surface = new FxRenderSurface(gc);
        RenderColor renderColor = toRenderColor(color);
        double localCx = cx - left;
        double localCy = cy - top;

        if (!ledgerYs.isEmpty()) {
            surface.setStroke(renderColor);
            surface.setLineWidth(Math.max(1.0, gapPx * 0.12));
            double halfLine = gapPx * 1.6;
            for (double ly : ledgerYs) {
                double localY = ly - top;
                surface.strokeLine(localCx - halfLine, localY, localCx + halfLine, localY);
            }
        }

        surface.setFill(renderColor);
        ScorePainter.paintNotehead(surface, Glyph.NOTEHEAD_BLACK, localCx, localCy, gapPx);

        if (detectedPitch.alter() != keySignature.alter(detectedPitch.step())) {
            // Use the absolute alteration: cancelling a key-signature sharp/flat
            // needs a natural sign, not a flat/sharp relative to the key.
            Glyph accidentalGlyph = GlyphMapper.accidentalGlyph(
                    Accidental.fromAlter(detectedPitch.alter()));
            String codepoint = SmuflGlyphs.codepoint(accidentalGlyph);
            if (codepoint != null) {
                // Sheetmusic4J engraves accidentals at 4x the staff gap.
                double accidentalSize = gapPx * 4.0;
                double accidentalX = localCx - gapPx * 1.5;
                surface.setFill(renderColor);
                surface.drawSmuflGlyph(codepoint,
                        accidentalX - SmuflGlyphs.halfAdvanceWidth(accidentalGlyph, accidentalSize),
                        localCy, accidentalSize);
            }
        }

        canvas.setManaged(false);
        canvas.setLayoutX(left);
        canvas.setLayoutY(top);
        canvas.setMouseTransparent(true);
        return canvas;
    }

    private static RenderColor toRenderColor(Color color) {
        return new RenderColor(
                (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255),
                (int) Math.round(color.getOpacity() * 255));
    }

    private static NoteAnchor findAnchor(LayoutResult layout, MusicElement element) {
        for (NoteAnchor anchor : layout.noteAnchors()) {
            if (anchor.elementRef() == element) return anchor;
        }
        return null;
    }

    private static Pitch expectedPitch(MusicElement element) {
        if (element instanceof com.sheetmusic4j.core.model.Note note) {
            return note.pitch();
        }
        if (element instanceof Chord chord && !chord.notes().isEmpty()) {
            return chord.notes().get(0).pitch();
        }
        return null;
    }

    private static StaffLayout staffFor(LayoutResult layout, NoteAnchor anchor) {
        StaffLayout best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (StaffLayout staff : layout.staves()) {
            if (anchor.x() < staff.x() - 30 || anchor.x() > staff.x() + staff.width() + 30) {
                continue;
            }
            double top = staff.y();
            double bottom = staff.y() + 4.0 * staff.lineGap();
            double distance = anchor.y() < top ? top - anchor.y()
                    : anchor.y() > bottom ? anchor.y() - bottom : 0;
            if (distance < bestDistance) {
                best = staff;
                bestDistance = distance;
            }
        }
        return best;
    }

    private KeySignature keySignatureFor(MusicElement element) {
        Score score = sheetView.getScore();
        if (score == null) return KeySignature.cMajor();
        KeySignature fallback = KeySignature.cMajor();
        for (Part part : score.parts()) {
            KeySignature current = KeySignature.cMajor();
            for (Measure measure : part.measures()) {
                if (measure.attributes().isPresent()) {
                    Optional<KeySignature> key = measure.attributes().get().keySignature();
                    if (key.isPresent()) current = key.get();
                }
                fallback = current;
                if (measureContains(measure, element)) return current;
            }
        }
        return fallback;
    }

    private static boolean measureContains(Measure measure, MusicElement element) {
        for (MusicElement candidate : measure.elements()) {
            if (candidate == element) return true;
            if (candidate instanceof Chord chord) {
                for (com.sheetmusic4j.core.model.Note note : chord.notes()) {
                    if (note == element) return true;
                }
            }
        }
        return false;
    }

    private record DetectedNote(MusicElement expectedElement, int detectedWrittenMidi, Color color) { }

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

    /** Clears all highlights and detected-note markers. */
    public void clearAllHighlights() {
        sheetView.noteHighlights().clear();
        detectedNotes.clear();
        detectedNoteLayer.getChildren().clear();
    }

    /** Removes only the red detected-note overlays (keeps score highlights). */
    public void clearDetectedNotes() {
        detectedNotes.clear();
        detectedNoteLayer.getChildren().clear();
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