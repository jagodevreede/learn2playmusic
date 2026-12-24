package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen settings menu styled like the main menu: the same practice-room
 * backdrop, arrow selectors for the session options, and translucent cards for
 * click-track actions. Replaces the old floating settings panel.
 */
public final class SettingsMenuView extends StackPane {

    /** Actions performed by the host when the user changes a setting. */
    public interface Listener {
        default void onBack() { }
        default void onTempoChanged(String tempoValue) { }
        default void onMetronomeSoundChanged(Metronome.Sound sound) { }
        default void onCountInChanged(int bars) { }
        default void onNoteStartMsChanged(int noteStartMs) { }
        default void onNoteStartCommitted() { }
        default void onMetronomeStart() { }
        default void onMetronomeStop() { }
    }

    private static final List<Integer> COUNT_IN_OPTIONS = List.of(0, 1, 2, 4);

    private final SessionSettings settings;
    private final Listener listener;
    private final PracticeRoomBackdrop backdrop = new PracticeRoomBackdrop();
    private final Tooltip countInUnavailableTooltip = new Tooltip(
            "Count-in is not available when starting on the first note.");

    private final ArrowSelector<Integer> countInSelector;
    private final ArrowSelector<String> tempoSelector;
    private final ArrowSelector<Metronome.Sound> soundSelector;
    private final NoteStartControl noteStartControl;
    private final Button metroStartBtn = new Button("Start Metronome");
    private final Button metroStopBtn = new Button("Stop Metronome");
    private final Button backBtn = new Button("\u2039  Main menu");
    private final Tooltip backTooltip = new Tooltip("Back to the main menu (Esc)");
    private final Label hintLabel = label("", "menu-hint");

    public SettingsMenuView(SessionSettings settings, Listener listener) {
        this.settings = settings;
        this.listener = listener != null ? listener : new Listener() { };

        getStyleClass().add("settings-menu");
        setFocusTraversable(true);
        Rectangle clip = new Rectangle();
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        countInSelector = new ArrowSelector<>("COUNT-IN",
                COUNT_IN_OPTIONS, SettingsMenuView::countInLabel, 272);
        tempoSelector = new ArrowSelector<>("TEMPO",
                tempoOptions(), SettingsMenuView::tempoLabel, 272);
        soundSelector = new ArrowSelector<>("METRONOME",
                List.of(Metronome.Sound.values()), SettingsMenuView::soundLabel, 272);
        noteStartControl = new NoteStartControl(settings.getNoteStartMs(),
                this.listener::onNoteStartMsChanged, this.listener::onNoteStartCommitted);

        countInSelector.setOnChanged(this.listener::onCountInChanged);
        tempoSelector.setOnChanged(value -> this.listener.onTempoChanged(
                UiChoices.AUTO_TEMPO.equals(value) ? "auto" : value));
        soundSelector.setOnChanged(this.listener::onMetronomeSoundChanged);

        for (Button button : List.of(metroStartBtn, metroStopBtn, backBtn)) {
            button.getStyleClass().add("glass-button");
            button.setFocusTraversable(true);
        }
        metroStartBtn.setOnAction(e -> this.listener.onMetronomeStart());
        metroStopBtn.setOnAction(e -> this.listener.onMetronomeStop());
        backBtn.setOnAction(e -> this.listener.onBack());
        Tooltip.install(backBtn, backTooltip);

        Region scrim = new Region();
        scrim.getStyleClass().add("settings-menu-scrim");
        scrim.setMouseTransparent(true);

        Label kicker = label("SETTINGS", "menu-kicker");
        Label title = label("Settings", "menu-title");
        Label subtitle = label("Tune the click, tempo and note-start defaults.", "menu-subtitle");

        VBox selectors = new VBox(8, tempoSelector, soundSelector, countInSelector);
        selectors.setAlignment(Pos.CENTER_LEFT);

        HBox noteStartRow = new HBox(noteStartControl);
        noteStartRow.setAlignment(Pos.CENTER);
        noteStartRow.setMaxWidth(Double.MAX_VALUE);
        VBox noteStartCard = new VBox(8, cardTitle("NOTE START"), noteStartRow);
        noteStartCard.getStyleClass().add("settings-card");
        noteStartCard.setPrefWidth(660);
        noteStartCard.setMaxWidth(660);

        VBox clickCard = new VBox(10,
                cardTitle("CLICK TRACK"),
                settingsRow("Metronome", new HBox(8, metroStartBtn, metroStopBtn)));
        clickCard.getStyleClass().add("settings-card");
        clickCard.setPrefWidth(660);
        clickCard.setMaxWidth(660);

        hintLabel.setText("\u2190 \u2192  Adjust    Tab  Switch field    Esc  Back");
        HBox footerRow = new HBox(14, backBtn, hintLabel);
        footerRow.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(kicker, title, subtitle,
                spacer(16), selectors,
                spacer(12), noteStartCard,
                spacer(12), clickCard,
                spacer(14), footerRow);
        content.getStyleClass().add("settings-menu-content");
        content.setAlignment(Pos.CENTER_LEFT);
        content.setFillWidth(false);
        content.setPrefWidth(660);
        content.setMaxWidth(660);
        StackPane.setAlignment(content, Pos.CENTER_LEFT);

        getChildren().addAll(backdrop, scrim, content);

        backdrop.setInstrument(settings.getTunerInstrument());
        backdrop.applyDifficulty(settings.getDifficulty(), false);
        refresh();
        setMetronomeState(false, false);
        setBackLabel("Main menu");

        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!isVisible() || event.isConsumed()
                    || event.isMetaDown() || event.isControlDown() || event.isAltDown()) {
                return;
            }
            if (event.getCode() == KeyCode.ESCAPE) {
                this.listener.onBack();
                event.consume();
            }
        });
    }

    // ----------------------------------------------------------------------
    // Public API
    // ----------------------------------------------------------------------

    /** Show the selected instrument's practice room. */
    public void setInstrument(TransposingInstrument instrument) {
        backdrop.setInstrument(instrument);
    }

    /** Show a difficulty without firing the change callback. */
    public void setDifficulty(Difficulty difficulty) {
        if (difficulty == null) return;
        backdrop.applyDifficulty(difficulty, false);
    }

    /** Set the label after the back chevron ("Main menu", "Practice", ...). */
    public void setBackLabel(String label) {
        String target = label == null || label.isBlank() ? "Back" : label;
        backBtn.setText("\u2039  " + target);
        backTooltip.setText("Back to " + target.toLowerCase(Locale.ROOT) + " (Esc)");
    }

    /** Reload every control from the shared settings model. */
    public void refresh() {
        tempoSelector.setValues(tempoOptions());
        String tempoValue = settings.getTempoSource() == SessionSettings.TempoSource.AUTO
                ? UiChoices.AUTO_TEMPO : UiFormatting.trimNumber(settings.getManualBpm());
        tempoSelector.setValue(tempoValue);
        soundSelector.setValue(settings.getMetronomeSound());
        countInSelector.setValue(settings.getCountInBars());
        noteStartControl.setNoteStartMs(settings.getNoteStartMs());

        boolean countInAvailable = settings.isCountInAvailable();
        countInSelector.setDisable(!countInAvailable);
        if (countInAvailable) {
            Tooltip.uninstall(countInSelector, countInUnavailableTooltip);
        } else {
            Tooltip.install(countInSelector, countInUnavailableTooltip);
        }
    }

    public void setMetronomeState(boolean running, boolean available) {
        metroStartBtn.setDisable(running || !available);
        metroStopBtn.setDisable(!running);
    }

    public void requestSettingsFocus() {
        tempoSelector.requestFocus();
        Platform.runLater(tempoSelector::requestFocus);
    }

    // ----------------------------------------------------------------------
    // Layout helpers
    // ----------------------------------------------------------------------

    private List<String> tempoOptions() {
        List<String> options = new ArrayList<>();
        options.add(UiChoices.AUTO_TEMPO);
        options.addAll(UiChoices.TEMPO_PRESETS);
        String manual = UiFormatting.trimNumber(settings.getManualBpm());
        if (!options.contains(manual)) {
            options.add(manual);
        }
        return options;
    }

    private static String tempoLabel(String value) {
        return UiChoices.AUTO_TEMPO.equals(value) ? "Auto (from score)" : value + " BPM";
    }

    private static String soundLabel(Metronome.Sound sound) {
        if (sound == null) return "";
        String name = sound.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static String countInLabel(int bars) {
        return bars == 1 ? "1 bar" : bars + " bars";
    }

    private static HBox settingsRow(String name, Region control) {
        Label rowLabel = label(name, "settings-row-label");
        HBox row = new HBox(12, rowLabel, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label cardTitle(String text) {
        return label(text, "settings-card-title");
    }

    private static Region spacer(double height) {
        Region region = new Region();
        region.setMinHeight(height);
        region.setPrefHeight(height);
        return region;
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }
}
