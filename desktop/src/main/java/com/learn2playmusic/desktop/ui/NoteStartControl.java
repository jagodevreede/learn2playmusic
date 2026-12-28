package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.desktop.settings.SessionSettings;
import java.util.function.IntConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/**
 * Slider for the minimum stable-pitch duration before a note counts.
 * Shows the current value in milliseconds and a ruler of the equivalent note
 * values at 120 BPM (1/64, 1/32, 1/16 and 1/8).
 */
final class NoteStartControl extends VBox {

    private static final double WIDTH = 540.0;
    /** Approximate horizontal inset of a JavaFX slider's track inside its control. */
    private static final double SLIDER_TRACK_INSET = 8.0;
    private static final double RULER_LABEL_WIDTH = 58.0;
    /** Note values at 120 BPM that fall inside the 20-250 ms slider range. */
    private static final double[] RULER_TICK_MS = {31.25, 62.5, 125.0, 250.0};
    private static final String[] RULER_TICK_LABELS = {"1/64", "1/32", "1/16", "1/8"};
    /** Whole-note length in ms at 120 BPM (a quarter note is 500 ms). */
    private static final double WHOLE_NOTE_MS_AT_120_BPM = 4.0 * 60_000.0 / 120.0;

    private final Label readoutLabel = label("", "tuner-cutoff");
    private final Slider slider = new Slider(
            SessionSettings.NOTE_START_MIN_MS,
            SessionSettings.NOTE_START_MAX_MS,
            SessionSettings.NOTE_START_DEFAULT_MS);
    private final IntConsumer onChanged;
    private final Runnable onCommitted;
    private int noteStartMs;
    /** True while the slider is set programmatically; suppresses the callback. */
    private boolean syncing = false;

    NoteStartControl(int initialMs, IntConsumer onChanged, Runnable onCommitted) {
        this.onChanged = onChanged != null ? onChanged : ms -> { };
        this.onCommitted = onCommitted != null ? onCommitted : () -> { };
        this.noteStartMs = SessionSettings.clampNoteStartMs(initialMs);
        setSpacing(5);
        setAlignment(Pos.CENTER);
        setMaxWidth(Region.USE_PREF_SIZE);

        slider.getStyleClass().add("gain-slider");
        slider.setPrefWidth(WIDTH);
        slider.setMinWidth(WIDTH);
        slider.setMaxWidth(WIDTH);
        slider.setBlockIncrement(10);
        slider.setShowTickMarks(false);
        slider.setShowTickLabels(false);
        slider.setValue(noteStartMs);
        Tooltip.install(slider, new Tooltip(
                "How long a pitch must stay stable before it counts as a note.\n"
                        + "Raise it to ignore brief false notes; lower it for faster response.\n"
                        + "Marks show note values at 120 BPM."));
        slider.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (syncing) return;
            double raw = newValue.doubleValue();
            int ms = quantizeNoteStartMs(raw);
            if (Math.abs(raw - ms) > 1e-9) {
                syncing = true;
                try {
                    slider.setValue(ms);
                } finally {
                    syncing = false;
                }
            }
            if (ms == noteStartMs) return;
            noteStartMs = ms;
            updateReadout();
            this.onChanged.accept(ms);
        });
        slider.valueChangingProperty().addListener((obs, wasChanging, changing) -> {
            if (wasChanging && !changing) this.onCommitted.run();
        });
        slider.setOnMouseReleased(e -> this.onCommitted.run());
        slider.setOnKeyReleased(e -> this.onCommitted.run());

        updateReadout();
        getChildren().addAll(readoutLabel, slider, createRuler());
    }

    /** Set the value programmatically without firing callbacks. */
    void setNoteStartMs(int ms) {
        int clamped = SessionSettings.clampNoteStartMs(ms);
        noteStartMs = clamped;
        syncing = true;
        try {
            slider.setValue(clamped);
        } finally {
            syncing = false;
        }
        updateReadout();
    }

    int getNoteStartMs() {
        return noteStartMs;
    }

    private void updateReadout() {
        readoutLabel.setText(formatNoteStart(noteStartMs));
    }

    private static Label label(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    /** Horizontal ruler under the slider, marked in 120 BPM note values. */
    private static Pane createRuler() {
        Pane ruler = new Pane();
        ruler.setPrefSize(WIDTH, 30);
        ruler.setMinSize(WIDTH, 30);
        ruler.setMaxSize(WIDTH, 30);
        ruler.setMouseTransparent(true);
        double trackWidth = WIDTH - 2 * SLIDER_TRACK_INSET;
        for (int i = 0; i < RULER_TICK_MS.length; i++) {
            double ms = RULER_TICK_MS[i];
            double x = SLIDER_TRACK_INSET + noteStartFraction(ms) * trackWidth;
            Rectangle mark = new Rectangle(1, 5, Color.web("#83878b"));
            mark.setLayoutX(x - 0.5);
            mark.setLayoutY(0);
            VBox tick = new VBox(0,
                    label(RULER_TICK_LABELS[i], "tuner-tick"),
                    label(Math.round(ms) + " ms", "tuner-ruler-ms"));
            tick.setAlignment(Pos.CENTER);
            tick.setPrefWidth(RULER_LABEL_WIDTH);
            tick.setLayoutX(x - RULER_LABEL_WIDTH / 2.0);
            tick.setLayoutY(5);
            ruler.getChildren().addAll(mark, tick);
        }
        return ruler;
    }

    /** Fraction of the slider range (0 = 20 ms, 1 = 250 ms) for a duration. */
    static double noteStartFraction(double ms) {
        double clamped = Math.max(SessionSettings.NOTE_START_MIN_MS,
                Math.min(SessionSettings.NOTE_START_MAX_MS, ms));
        return (clamped - SessionSettings.NOTE_START_MIN_MS)
                / (double) (SessionSettings.NOTE_START_MAX_MS - SessionSettings.NOTE_START_MIN_MS);
    }

    /** Round a raw slider value to whole milliseconds and clamp to the supported range. */
    static int quantizeNoteStartMs(double value) {
        if (!Double.isFinite(value)) return SessionSettings.NOTE_START_DEFAULT_MS;
        long rounded = Math.round(value);
        if (rounded <= SessionSettings.NOTE_START_MIN_MS) return SessionSettings.NOTE_START_MIN_MS;
        if (rounded >= SessionSettings.NOTE_START_MAX_MS) return SessionSettings.NOTE_START_MAX_MS;
        return (int) rounded;
    }

    /** Nearest standard note value at 120 BPM (e.g. 50 ms is approximately a 1/32 note). */
    static String noteValueAt120Bpm(int ms) {
        int clamped = SessionSettings.clampNoteStartMs(ms);
        int denominator = (int) Math.pow(2.0,
                Math.round(Math.log(WHOLE_NOTE_MS_AT_120_BPM / clamped) / Math.log(2.0)));
        return denominator == 1 ? "whole" : "1/" + denominator;
    }

    static String formatNoteStart(int ms) {
        int clamped = SessionSettings.clampNoteStartMs(ms);
        return "Note start: " + clamped + " ms \u00B7 \u2248 "
                + noteValueAt120Bpm(clamped) + " note at 120 BPM";
    }
}
