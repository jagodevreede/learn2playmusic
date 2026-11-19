package com.learn2playmusic.desktop;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/**
 * Chromatic tuner screen.
 *
 * <p>Listens to the shared {@link MicInput}, finds the closest equal-tempered
 * note for each detected pitch, and shows how many cents sharp/flat it is.
 * All updates are throttled and marshalled onto the JavaFX thread.
 */
public class TunerView extends VBox implements MicInput.PitchListener {

    private static final String[] NOTE_NAMES = {
            "C", "C\u266F", "D", "D\u266F", "E", "F",
            "F\u266F", "G", "G\u266F", "A", "A\u266F", "B"
    };

    private static final String GREEN = "#5cdb8a";
    private static final String AMBER = "#e0ad4a";
    private static final String RED = "#ef6b6b";

    /** Minimum YIN probability before a pitch reading is used. */
    private static final double MIN_CONFIDENCE = 0.60;
    /** Minimum delay between UI updates (ms) - pitch frames arrive very often. */
    private static final long UPDATE_INTERVAL_MS = 50;
    /** Full-scale deflection of the meter. */
    private static final double METER_RANGE_CENTS = 50.0;
    private static final double METER_WIDTH = 540.0;

    private final Label noteLabel = label("", "tuner-note");
    private final Label centsLabel = label("\u2014 \u00A2", "tuner-cents");
    private final Label freqLabel = label("\u2014 Hz", "tuner-freq");
    private final Label statusLabel = label("Start the mic, then play a sustained note", "tuner-hint");
    private final Rectangle needle = new Rectangle(4, 26, Color.web("#414548"));

    private volatile boolean active = false;
    private volatile long lastUiRequestMs = 0;
    private String shownNote = "";
    private double shownCents = 0;

    public TunerView() {
        getStyleClass().add("tuner-screen");
        setAlignment(Pos.CENTER);

        noteLabel.setText("\u2014");
        noteLabel.setStyle("-fx-text-fill: #8d9195;");

        Region track = new Region();
        track.getStyleClass().add("tuner-track");
        track.setPrefSize(METER_WIDTH, 12);
        track.setMaxSize(METER_WIDTH, 12);

        double zoneWidth = METER_WIDTH * 10.0 / (METER_RANGE_CENTS * 2);
        Region inTuneZone = new Region();
        inTuneZone.getStyleClass().add("tuner-zone");
        inTuneZone.setPrefSize(zoneWidth, 12);
        inTuneZone.setMaxSize(zoneWidth, 12);

        Rectangle centerLine = new Rectangle(2, 24, Color.web("#8d9195"));

        StackPane meter = new StackPane(track, inTuneZone, centerLine, needle);
        meter.setPrefSize(METER_WIDTH, 26);
        StackPane.setAlignment(centerLine, Pos.CENTER);
        StackPane.setAlignment(needle, Pos.CENTER);

        HBox ticks = new HBox();
        ticks.setPrefWidth(METER_WIDTH);
        ticks.setAlignment(Pos.CENTER_LEFT);
        ticks.getChildren().add(tick("\u221250"));
        for (String value : new String[]{"\u221225", "0", "+25", "+50"}) {
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            ticks.getChildren().addAll(spacer, tick(value));
        }

        VBox card = new VBox(14,
                label("A4 = 440 Hz  \u00B7  EQUAL TEMPERAMENT", "tuner-hint"),
                noteLabel, centsLabel, freqLabel, meter, ticks, statusLabel);
        card.getStyleClass().add("tuner-card");
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(Region.USE_PREF_SIZE);

        getChildren().add(card);
    }

    private static Label label(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    private static Label tick(String text) {
        Label l = label(text, "tuner-tick");
        l.setMinWidth(28);
        return l;
    }

    /** Enables/disables reacting to pitch events (only the visible screen should update). */
    public void setActive(boolean active) {
        this.active = active;
        if (!active) {
            shownNote = "";
            shownCents = 0;
            Platform.runLater(this::resetDisplay);
        }
    }

    @Override
    public void onPitchDetected(double frequencyHz, double confidence, long timestampMs) {
        if (!active || frequencyHz <= 0 || confidence < MIN_CONFIDENCE) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastUiRequestMs < UPDATE_INTERVAL_MS) {
            return;  // keep the last value until the next frame
        }
        lastUiRequestMs = now;

        double midiFloat = 69.0 + 12.0 * (Math.log(frequencyHz / 440.0) / Math.log(2.0));
        int nearest = (int) Math.round(midiFloat);
        double cents = (midiFloat - nearest) * 100.0;
        String name = NOTE_NAMES[Math.floorMod(nearest, NOTE_NAMES.length)] + (nearest / 12 - 1);

        Platform.runLater(() -> apply(name, cents, frequencyHz));
    }

    @Override
    public void onSilence() {
        if (active) {
            Platform.runLater(this::resetDisplay);
        }
    }

    /** Populates plausible values for screenshot verification only. */
    public void showDemoValues() {
        apply("A4", 12.0, 440.0);
    }

    private void resetDisplay() {
        noteLabel.setText("\u2014");
        noteLabel.setStyle("-fx-text-fill: #8d9195;");
        centsLabel.setText("\u2014 \u00A2");
        centsLabel.setStyle("-fx-text-fill: #8d9195;");
        freqLabel.setText("\u2014 Hz");
        statusLabel.setText("Start the mic, then play a sustained note");
        needle.setFill(Color.web("#414548"));
        needle.setTranslateX(0);
    }

    private void apply(String noteName, double cents, double frequencyHz) {
        if (!noteName.equals(shownNote)) {
            shownNote = noteName;
            shownCents = cents;  // don't smooth across a note change
        } else {
            shownCents = 0.7 * shownCents + 0.3 * cents;
        }

        double offset = Math.min(METER_RANGE_CENTS, Math.max(-METER_RANGE_CENTS, shownCents));
        double abs = Math.abs(offset);
        String color = abs <= 5 ? GREEN : (abs <= 25 ? AMBER : RED);

        noteLabel.setText(noteName);
        noteLabel.setStyle("-fx-text-fill: " + color + ";");
        centsLabel.setText(String.format("%+.0f \u00A2", offset));
        centsLabel.setStyle("-fx-text-fill: " + color + ";");
        freqLabel.setText(String.format("%.1f Hz", frequencyHz));
        statusLabel.setText(abs <= 5 ? "In tune"
                : (offset > 0 ? "Slightly sharp \u2192" : "\u2190 Slightly flat"));
        needle.setFill(Color.web(color));
        needle.setTranslateX(offset / METER_RANGE_CENTS * (METER_WIDTH / 2.0 - 3.0));
    }
}
