package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.music.PitchMath;
import com.learn2playmusic.desktop.audio.MicInput;
import com.learn2playmusic.desktop.audio.SystemInputVolume;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import com.learn2playmusic.desktop.util.UiFormatting;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.StringConverter;

/**
 * Chromatic tuner screen.
 *
 * <p>Listens to the shared {@link MicInput}, finds the closest equal-tempered
 * note for each detected pitch, and shows how many cents sharp/flat it is.
 * The note shown is the written pitch for the selected instrument (see
 * {@link TransposingInstrument}); the frequency readout stays concert pitch.
 * Also hosts the mic-volume slider, live input gauge, a draggable note
 * cutoff line and a note-start slider with 120 BPM note-value markers. The
 * volume slider drives the macOS system input volume (see
 * {@link SystemInputVolume}) so the level is dialled in before the ADC, where
 * clipping happens — a purely software gain afterwards could only turn a
 * clipped signal down. The cutoff is the post-gain peak level below which
 * pitch frames are ignored (button clicks, breath noise). The note-start
 * slider sets how long a pitch must remain stable before it counts as a note.
 * All updates are throttled and marshalled onto the JavaFX thread.
 */
public class TunerView extends VBox implements MicInput.PitchListener, MicInput.LevelListener {

    private static final String GREEN = "#5cdb8a";
    private static final String AMBER = "#e0ad4a";
    private static final String RED = "#ef6b6b";

    /** Minimum YIN probability before a pitch reading is used. */
    private static final double MIN_CONFIDENCE = 0.60;
    /** Minimum delay between UI updates (ms) - pitch frames arrive very often. */
    private static final long UPDATE_INTERVAL_MS = 50;
    /** Full-scale deflection of the meter. */
    private static final double METER_RANGE_CENTS = 50.0;
    static final double METER_WIDTH = 540.0;
    /** Gauge spans this many dB below full scale (0 = clipping). */
    private static final double GAUGE_RANGE_DB = 48.0;
    private static final double LEVEL_METER_HEIGHT = 26.0;
    private static final double CUTOFF_MARKER_WIDTH = 10.0;
    private static final String CUTOFF_COLOR = "#e0ad4a";
    private static final long LEVEL_UPDATE_INTERVAL_MS = 50;
    private static final long CLIP_HOLD_MS = 1500;

    private final Label noteLabel = label("", "tuner-note");
    private final Label centsLabel = label("\u2014 \u00A2", "tuner-cents");
    private final Label freqLabel = label("\u2014 Hz", "tuner-freq");
    private final Label statusLabel = label("Play a sustained note", "tuner-hint");
    private final Label referencePitchLabel = label("", "tuner-hint");
    private final Label levelLabel = label("Input level \u2014 play a note", "tuner-hint");
    private final Label cutoffLabel = label("", "tuner-cutoff");
    private final Label percentLabel = label("\u2014%", "tuner-freq");
    private final Rectangle needle = new Rectangle(4, 26, Color.web("#414548"));
    private final Rectangle levelFill = new Rectangle(0, 12, Color.web("#414548"));
    private final Rectangle cutoffLine =
            new Rectangle(2, LEVEL_METER_HEIGHT, Color.web(CUTOFF_COLOR));
    private final Rectangle cutoffKnob = new Rectangle(10, 10, Color.web(CUTOFF_COLOR));
    private final StackPane cutoffMarker = new StackPane(cutoffLine, cutoffKnob);
    private final NoteStartControl noteStartControl;
    /** macOS system input volume, 0-100%. Position is synced from the OS. */
    private final Slider micSlider = new Slider(0, 100, 50);
    private final ChoiceBox<TransposingInstrument> instrumentBox = new ChoiceBox<>();
    private final Consumer<TransposingInstrument> onInstrumentChanged;
    private final DoubleConsumer onNoteCutoffChanged;
    private final IntConsumer onNoteStartMsChanged;
    private final Runnable onSettingsCommitted;

    /** Instrument whose written pitch is displayed instead of concert pitch. */
    private TransposingInstrument instrument;
    /** Tuning reference for A4 (Hz); drives the frequency-to-note conversion. */
    private double referencePitchHz = 440.0;
    /** Current draggable note-level cutoff in dBFS. */
    private double noteCutoffDb;
    /** True while the cutoff marker is being dragged. */
    private boolean draggingCutoff = false;
    /** True while the dropdown is set programmatically; suppresses the callback. */
    private boolean syncingInstrument = false;

    /** Whether the system input volume could be read (macOS + osascript). */
    private boolean systemInputAvailable = SystemInputVolume.isAvailable();
    /** True while the slider is set programmatically; suppresses write-back. */
    private boolean syncingSlider = false;

    private volatile boolean active = false;
    private volatile long lastUiRequestMs = 0;
    private volatile long lastLevelRequestMs = 0;
    private volatile long clipHoldUntilMs = 0;
    private String shownNote = "";
    private double shownCents = 0;
    private double shownPeakDb = -96.0;
    /** Last detected concert note, kept so an instrument change can re-render it. */
    private volatile int lastConcertMidi = -1;
    private volatile double lastCents = 0;
    private volatile double lastFreqHz = 0;

    public TunerView(TransposingInstrument initialInstrument,
                     Consumer<TransposingInstrument> onInstrumentChanged,
                     double referencePitchHz,
                     double initialNoteCutoffDb,
                     int initialNoteStartMs,
                     DoubleConsumer onNoteCutoffChanged,
                     IntConsumer onNoteStartMsChanged,
                     Runnable onSettingsCommitted) {
        this.instrument = initialInstrument != null
                ? initialInstrument : TransposingInstrument.DEFAULT;
        this.onInstrumentChanged = onInstrumentChanged != null
                ? onInstrumentChanged : chosen -> { };
        this.onNoteCutoffChanged = onNoteCutoffChanged != null
                ? onNoteCutoffChanged : db -> { };
        this.onNoteStartMsChanged = onNoteStartMsChanged != null
                ? onNoteStartMsChanged : ms -> { };
        this.onSettingsCommitted = onSettingsCommitted != null
                ? onSettingsCommitted : () -> { };
        this.noteCutoffDb = SessionSettings.clampNoteCutoffDb(initialNoteCutoffDb);
        this.noteStartControl = new NoteStartControl(
                initialNoteStartMs, this.onNoteStartMsChanged, this.onSettingsCommitted);
        setReferencePitchHz(referencePitchHz);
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

        // Input-level gauge: peak level after the software gain, with a
        // draggable cutoff line at the minimum level accepted as a note.
        Region levelTrack = new Region();
        levelTrack.getStyleClass().add("tuner-track");
        levelTrack.setPrefSize(METER_WIDTH, 12);
        levelTrack.setMaxSize(METER_WIDTH, 12);
        cutoffMarker.setPrefSize(CUTOFF_MARKER_WIDTH, LEVEL_METER_HEIGHT);
        cutoffMarker.setMaxSize(CUTOFF_MARKER_WIDTH, LEVEL_METER_HEIGHT);
        cutoffMarker.setMouseTransparent(true);
        StackPane levelMeter = new StackPane(levelTrack, levelFill, cutoffMarker);
        levelMeter.setPrefSize(METER_WIDTH, LEVEL_METER_HEIGHT);
        levelMeter.setMaxSize(METER_WIDTH, LEVEL_METER_HEIGHT);
        levelMeter.setCursor(Cursor.H_RESIZE);
        StackPane.setAlignment(levelFill, Pos.CENTER_LEFT);
        StackPane.setAlignment(cutoffMarker, Pos.CENTER_LEFT);
        Tooltip.install(levelMeter, new Tooltip(
                "Drag the line to set the note cutoff: sounds below it are ignored"));
        levelMeter.setOnMousePressed(e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;
            draggingCutoff = true;
            updateCutoffFromGaugeX(e.getX());
        });
        levelMeter.setOnMouseDragged(e -> {
            if (!draggingCutoff) return;
            updateCutoffFromGaugeX(e.getX());
        });
        levelMeter.setOnMouseReleased(e -> {
            if (!draggingCutoff) return;
            draggingCutoff = false;
            onSettingsCommitted.run();
        });

        // Mic volume slider: drives the macOS system input volume so the
        // level is set before the ADC. Writes are coalesced on a worker
        // thread; the OS persists the value itself (left as set on exit).
        micSlider.getStyleClass().add("gain-slider");
        micSlider.setPrefWidth(360);
        micSlider.setMajorTickUnit(25);
        micSlider.setMinorTickCount(4);
        micSlider.setShowTickMarks(true);
        micSlider.setShowTickLabels(true);
        micSlider.setLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Double value) {
                return formatPercent((int) Math.round(value));
            }

            @Override
            public Double fromString(String string) {
                return Double.valueOf(string.replace("%", ""));
            }
        });
        Tooltip.install(micSlider, new Tooltip(
                "macOS system input volume \u2014 set before clipping;\n"
                        + "also affects other apps (Zoom, Teams, \u2026)"));
        if (!systemInputAvailable) {
            micSlider.setDisable(true);
            percentLabel.setText("n/a");
        }
        micSlider.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (syncingSlider) return;
            int percent = SystemInputVolume.clampPercent(
                    (int) Math.round(newValue.doubleValue()));
            percentLabel.setText(formatPercent(percent));
            SystemInputVolume.setPercentAsync(percent);
        });

        // Instrument dropdown: the note is shown as written for this
        // instrument (transposed up from the detected concert pitch).
        instrumentBox.getItems().addAll(TransposingInstrument.values());
        instrumentBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(TransposingInstrument value) {
                return value == null ? "" : value.displayName();
            }

            @Override
            public TransposingInstrument fromString(String string) {
                for (TransposingInstrument candidate : TransposingInstrument.values()) {
                    if (candidate.displayName().equalsIgnoreCase(string)) return candidate;
                }
                return TransposingInstrument.DEFAULT;
            }
        });
        instrumentBox.setValue(instrument);
        instrumentBox.setPrefWidth(260);
        Tooltip.install(instrumentBox, new Tooltip(
                "Shows written pitch and filters out-of-range notes"));
        instrumentBox.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldValue, newValue) -> {
                    if (syncingInstrument || newValue == null) return;
                    instrument = newValue;
                    onInstrumentChanged.accept(newValue);
                    rerenderLastNote();
                });

        HBox instrumentRow = new HBox(10,
                label("Instrument", "tuner-hint"), instrumentBox);
        instrumentRow.setAlignment(Pos.CENTER_LEFT);

        HBox volumeRow = new HBox(10,
                label("Mic volume", "tuner-hint"), micSlider, percentLabel);
        volumeRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(14,
                referencePitchLabel,
                noteLabel, centsLabel, freqLabel, meter, ticks, statusLabel,
                levelMeter, cutoffLabel, levelLabel, noteStartControl,
                instrumentRow, volumeRow);
        card.getStyleClass().add("tuner-card");
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(Region.USE_PREF_SIZE);

        getChildren().add(card);
        updateCutoffVisuals();
        refreshSystemVolume();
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
        if (active) {
            // The volume may have been changed in Sound settings meanwhile.
            refreshSystemVolume();
        } else {
            shownNote = "";
            shownCents = 0;
            Platform.runLater(this::resetDisplay);
        }
    }

    @Override
    public void onPitchDetected(double frequencyHz, double confidence, long timestampNs) {
        if (!active || frequencyHz <= 0 || confidence < MIN_CONFIDENCE) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastUiRequestMs < UPDATE_INTERVAL_MS) {
            return;  // keep the last value until the next frame
        }
        lastUiRequestMs = now;

        int nearest = PitchMath.frequencyToNearestMidi(frequencyHz, referencePitchHz);
        double cents = PitchMath.centsFromNearest(frequencyHz, referencePitchHz);
        lastConcertMidi = nearest;
        lastCents = cents;
        lastFreqHz = frequencyHz;

        // Show the written pitch for the selected instrument; the cents
        // deviation and the frequency readout stay at concert pitch.
        Platform.runLater(() -> apply(instrument.displayNoteName(nearest), cents, frequencyHz));
    }

    @Override
    public void onSilence() {
        if (active) {
            Platform.runLater(this::resetDisplay);
        }
    }

    @Override
    public void onLevel(MicInput.Level level) {
        if (!active) return;
        long now = System.currentTimeMillis();
        if (now - lastLevelRequestMs < LEVEL_UPDATE_INTERVAL_MS) return;
        lastLevelRequestMs = now;
        if (level.inputClipping()) clipHoldUntilMs = now + CLIP_HOLD_MS;
        Platform.runLater(() -> applyLevel(level));
    }

    /** Set the displayed instrument without firing the change callback (settings reset). */
    public void setInstrument(TransposingInstrument newInstrument) {
        if (newInstrument == null) return;
        instrument = newInstrument;
        syncingInstrument = true;
        try {
            instrumentBox.setValue(newInstrument);
        } finally {
            syncingInstrument = false;
        }
        rerenderLastNote();
    }

    /** Update the A4 reference pitch (e.g. after a settings reset). */
    public void setReferencePitchHz(double referencePitchHz) {
        if (!Double.isFinite(referencePitchHz) || referencePitchHz <= 0) return;
        this.referencePitchHz = referencePitchHz;
        referencePitchLabel.setText("A4 = " + UiFormatting.trimNumber(referencePitchHz)
                + " Hz  \u00B7  EQUAL TEMPERAMENT");
        rerenderLastNote();
    }

    /** Set the note cutoff programmatically (e.g. after a settings reset) without firing callbacks. */
    public void setNoteCutoffDb(double cutoffDb) {
        noteCutoffDb = SessionSettings.clampNoteCutoffDb(cutoffDb);
        updateCutoffVisuals();
    }

    public double getNoteCutoffDb() {
        return noteCutoffDb;
    }

    /** Set the note-start duration programmatically (e.g. after a settings reset). */
    public void setNoteStartMs(int noteStartMs) {
        noteStartControl.setNoteStartMs(noteStartMs);
    }

    public int getNoteStartMs() {
        return noteStartControl.getNoteStartMs();
    }

    /** Redraw the draggable cutoff marker and its label from {@link #noteCutoffDb}. */
    private void updateCutoffVisuals() {
        cutoffLabel.setText("Note cutoff: " + formatCutoffDb(noteCutoffDb)
                + " \u2014 drag the line to change");
        double x = gaugeFraction(noteCutoffDb) * METER_WIDTH;
        double markerX = Math.max(CUTOFF_MARKER_WIDTH / 2.0,
                Math.min(METER_WIDTH - CUTOFF_MARKER_WIDTH / 2.0, x));
        cutoffMarker.setTranslateX(markerX - CUTOFF_MARKER_WIDTH / 2.0);
    }

    /** Horizontal gauge fraction for a peak level in dBFS (0 = left/-48, 1 = right/0). */
    static double gaugeFraction(double dbfs) {
        return Math.max(0.0, Math.min(1.0,
                (dbfs + GAUGE_RANGE_DB) / GAUGE_RANGE_DB));
    }

    /** Convert a pointer x position on the level meter to a quantised cutoff. */
    static double cutoffDbfsFromGaugeX(double x) {
        double fraction = Math.max(0.0, Math.min(1.0, x / METER_WIDTH));
        double raw = fraction * GAUGE_RANGE_DB - GAUGE_RANGE_DB;
        double clamped = SessionSettings.clampNoteCutoffDb(raw);
        return Math.round(clamped * 2.0) / 2.0;
    }

    /** Drag the cutoff line live: update the UI, mic gate and settings model. */
    private void updateCutoffFromGaugeX(double x) {
        double cutoff = cutoffDbfsFromGaugeX(x);
        if (Math.abs(cutoff - noteCutoffDb) < 1e-9) return;
        noteCutoffDb = cutoff;
        updateCutoffVisuals();
        onNoteCutoffChanged.accept(noteCutoffDb);
    }

    static String formatCutoffDb(double db) {
        return UiFormatting.trimNumber(db) + " dBFS";
    }

    /** Re-render the currently shown note under the (new) instrument's transposition. */
    private void rerenderLastNote() {
        if (lastConcertMidi >= 0 && lastFreqHz > 0) {
            apply(instrument.displayNoteName(lastConcertMidi), lastCents, lastFreqHz);
        }
    }

    /**
     * Read the current macOS system input volume and move the slider to it
     * (without writing the value back). Called when the tuner is constructed
     * and each time it becomes visible, in case the volume was changed in
     * Sound settings in between.
     */
    public void refreshSystemVolume() {
        if (!SystemInputVolume.isAvailable()) return;
        SystemInputVolume.getPercentAsync(result -> Platform.runLater(() -> {
            if (result.isPresent()) {
                systemInputAvailable = true;
                int percent = result.getAsInt();
                syncingSlider = true;
                try {
                    micSlider.setValue(percent);
                    percentLabel.setText(formatPercent(percent));
                } finally {
                    syncingSlider = false;
                }
            } else {
                systemInputAvailable = false;
                micSlider.setDisable(true);
                percentLabel.setText("n/a");
            }
        }));
    }

    static String formatPercent(int percent) {
        return percent + "%";
    }

    private void applyLevel(MicInput.Level level) {
        shownPeakDb = Math.max(level.peakDbfs(), shownPeakDb - 2.0);
        boolean clipping = System.currentTimeMillis() < clipHoldUntilMs;

        double fraction = gaugeFraction(shownPeakDb);
        levelFill.setWidth(fraction * METER_WIDTH);

        String color;
        String text;
        if (clipping) {
            color = RED;
            text = systemInputAvailable
                    ? "CLIPPING at the mic \u2014 turn Mic volume down"
                    + " or move the mic back"
                    : "CLIPPING at the mic \u2014 lower the input volume in macOS"
                    + " Sound settings or move the mic back";
        } else if (shownPeakDb <= -48.0) {
            color = "#414548";
            text = "Input level \u2014 play a note";
        } else if (shownPeakDb < noteCutoffDb) {
            color = AMBER;
            text = "Below note cutoff (" + formatCutoffDb(noteCutoffDb) + ") \u2014 ignored";
        } else if (shownPeakDb < -30.0) {
            color = AMBER;
            text = "Very quiet \u2014 turn Mic volume up";
        } else if (shownPeakDb <= -6.0) {
            color = GREEN;
            text = "Good level";
        } else if (shownPeakDb <= -3.0) {
            color = AMBER;
            text = "Loud \u2014 turn Mic volume down a bit";
        } else {
            color = RED;
            text = "Too loud \u2014 turn Mic volume down";
        }
        levelFill.setFill(Color.web(color));
        levelLabel.setText(text);
        levelLabel.setStyle("-fx-text-fill: " + color + ";");
    }

    /** Populates plausible values for screenshot verification only. */
    public void showDemoValues() {
        apply("A4", 12.0, 440.0);
        shownPeakDb = -11.0;
        applyLevel(new MicInput.Level(-11.0, false));
        syncingSlider = true;
        try {
            micSlider.setValue(55);
            percentLabel.setText(formatPercent(55));
        } finally {
            syncingSlider = false;
        }
    }

    private void resetDisplay() {
        noteLabel.setText("\u2014");
        noteLabel.setStyle("-fx-text-fill: #8d9195;");
        centsLabel.setText("\u2014 \u00A2");
        centsLabel.setStyle("-fx-text-fill: #8d9195;");
        freqLabel.setText("\u2014 Hz");
        statusLabel.setText("Play a sustained note");
        needle.setFill(Color.web("#414548"));
        needle.setTranslateX(0);
        shownPeakDb = -96.0;
        lastConcertMidi = -1;
        lastFreqHz = 0;
        clipHoldUntilMs = 0;
        levelFill.setWidth(0);
        levelFill.setFill(Color.web("#414548"));
        levelLabel.setText("Input level \u2014 play a note");
        levelLabel.setStyle("-fx-text-fill: #8d9195;");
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
        String status;
        if (abs <= 5) {
            status = "In tune";
        } else if (offset > 0) {
            status = abs <= 25 ? "Slightly sharp \u2192" : "Sharp \u2192";
        } else {
            status = abs <= 25 ? "\u2190 Slightly flat" : "\u2190 Flat";
        }
        statusLabel.setText(status);
        needle.setFill(Color.web(color));
        needle.setTranslateX(offset / METER_RANGE_CENTS * (METER_WIDTH / 2.0 - 3.0));
    }
}
