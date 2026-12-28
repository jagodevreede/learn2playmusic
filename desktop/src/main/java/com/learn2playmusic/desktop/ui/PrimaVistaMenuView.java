package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.PrimaVistaGenerator;
import com.learn2playmusic.core.exercise.PrimaVistaLevel;
import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoringEngine;
import com.learn2playmusic.desktop.Main;
import com.learn2playmusic.desktop.performance.PrimaVistaTimeBonus;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import com.learn2playmusic.desktop.util.UiFormatting;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * Main-menu Prima Vista screen: pick the written note range and a register
 * (Whole / Lower / Middle / Upper), then play a fresh random Easy round.
 */
public final class PrimaVistaMenuView extends StackPane {

    static final int COLUMNS = 4;
    private static final double TILE_WIDTH = 146;
    private static final double TILE_HEIGHT = 136;
    private static final double TILE_GAP = 10;
    private static final String DESCRIPTION =
            "Sight-reading Easy: 16 random measures of 4/4 quarter notes, auto-armed on your "
                    + "first note. Two measures are visible at once. Choose the written note "
                    + "range, then a register; intervals grow from the band's width to an octave, "
                    + "and F\u266F, C\u266F, B\u266D, E\u266D unlock at measures 9, 11, 13 and 15.";

    private record LevelEntry(PrimaVistaLevel level, Exercise preview) { }

    private final SessionSettings settings;
    private final Consumer<PrimaVistaLevel> onChoose;
    private final Runnable onBack;
    private final ToIntFunction<String> progressPercent;
    private final Runnable onRangeChanged;
    private final PracticeRoomBackdrop backdrop = new PracticeRoomBackdrop();
    private final ArrowSelector<Integer> lowSelector;
    private final ArrowSelector<Integer> highSelector;
    private final HBox rangeRow;
    private final Label description = label("", "exercise-family-description");
    private final GridPane levelGrid = new GridPane();
    private final ScrollPane gridScroll = new ScrollPane(levelGrid);
    private final List<Button> tileButtons = new ArrayList<>();
    private final Label previewTitle = label("", "exercise-preview-title");
    private final Label previewMeta = label("", "exercise-preview-meta");
    private final Label previewProgress = label("", "exercise-preview-progress");
    private final Label hintLabel = label("", "menu-hint");

    private TransposingInstrument instrument = TransposingInstrument.DEFAULT;
    private List<LevelEntry> currentLevels = List.of();
    private int selectedIndex;
    private boolean syncingRange;

    public PrimaVistaMenuView(SessionSettings settings,
                              Consumer<PrimaVistaLevel> onChoose,
                              Runnable onBack,
                              ToIntFunction<String> progressPercent,
                              Runnable onRangeChanged) {
        this.settings = settings;
        this.onChoose = onChoose != null ? onChoose : level -> { };
        this.onBack = onBack != null ? onBack : () -> { };
        this.progressPercent = progressPercent != null ? progressPercent : id -> 0;
        this.onRangeChanged = onRangeChanged != null ? onRangeChanged : () -> { };

        getStyleClass().add("exercise-menu");
        setFocusTraversable(true);
        Rectangle clip = new Rectangle();
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        lowSelector = new ArrowSelector<>("LOWEST NOTE",
                List.of(60, 72), UiFormatting::writtenNoteLabel, 172);
        highSelector = new ArrowSelector<>("HIGHEST NOTE",
                List.of(60, 72), UiFormatting::writtenNoteLabel, 172);
        lowSelector.setWrap(false);
        highSelector.setWrap(false);
        lowSelector.focusedProperty().addListener((obs, oldV, newV) -> updateHint());
        highSelector.focusedProperty().addListener((obs, oldV, newV) -> updateHint());
        lowSelector.setOnChanged(this::changeRangeLow);
        highSelector.setOnChanged(this::changeRangeHigh);
        rangeRow = new HBox(8, lowSelector, highSelector);
        rangeRow.setAlignment(Pos.CENTER_LEFT);
        rangeRow.setMaxWidth(Region.USE_PREF_SIZE);
        rangeRow.getStyleClass().add("prima-vista-range");

        levelGrid.getStyleClass().add("level-grid");
        levelGrid.setHgap(TILE_GAP);
        levelGrid.setVgap(TILE_GAP);
        levelGrid.setAlignment(Pos.TOP_LEFT);
        levelGrid.setFocusTraversable(true);
        levelGrid.setOnMousePressed(e -> levelGrid.requestFocus());
        levelGrid.focusedProperty().addListener((obs, oldV, newV) -> updateHint());

        gridScroll.getStyleClass().add("exercise-grid-scroll");
        gridScroll.setFitToWidth(true);
        gridScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        gridScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        gridScroll.setPannable(false);
        gridScroll.setFocusTraversable(false);

        Region scrim = new Region();
        scrim.getStyleClass().add("exercise-menu-scrim");
        scrim.setMouseTransparent(true);

        description.setText(DESCRIPTION);
        description.setWrapText(true);
        description.setMaxWidth(622);

        VBox preview = new VBox(4, previewTitle, previewMeta, previewProgress);
        preview.getStyleClass().add("exercise-preview");

        Label kicker = label("PRIMA VISTA", "menu-kicker");
        Label title = label("Sight-reading practice", "menu-title");
        Label subtitle = label("Pick a range and register. Every run deals 16 new random measures.",
                "menu-subtitle");

        ScreenBackButton backBtn = new ScreenBackButton("Main menu", this.onBack);
        backBtn.setFocusTraversable(false);

        HBox footerRow = new HBox(14, hintLabel);
        footerRow.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(kicker, title, subtitle,
                spacer(16), rangeRow, description,
                spacer(10), gridScroll,
                spacer(12), preview,
                spacer(8), footerRow);
        content.getStyleClass().add("exercise-menu-content");
        content.setAlignment(Pos.CENTER_LEFT);
        content.setFillWidth(false);
        content.setPrefWidth(660);
        content.setMaxWidth(660);
        StackPane.setAlignment(content, Pos.CENTER_LEFT);

        getChildren().addAll(backdrop, scrim, content, backBtn);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);

        backdrop.applyDifficulty(settings.getDifficulty(), false);
        setInstrument(settings.getTunerInstrument());
    }

    // ----------------------------------------------------------------------
    // Public API
    // ----------------------------------------------------------------------

    public void setInstrument(TransposingInstrument instrument) {
        this.instrument = instrument != null ? instrument : TransposingInstrument.DEFAULT;
        backdrop.setInstrument(this.instrument);
        rebuildRangeChoices();
        refresh();
    }

    public void setDifficulty(com.learn2playmusic.core.scoring.Difficulty difficulty) {
        if (difficulty != null) backdrop.applyDifficulty(difficulty, false);
    }

    public void focusExercise(String exerciseId) {
        PrimaVistaLevel.fromId(exerciseId).ifPresent(level -> selectLevel(level.ordinal()));
    }

    public void refresh() {
        currentLevels = buildLevels();
        selectedIndex = Math.min(selectedIndex, Math.max(0, currentLevels.size() - 1));
        rebuildGrid();
        updateHint();
    }

    public void requestViewFocus() {
        levelGrid.requestFocus();
        Platform.runLater(levelGrid::requestFocus);
        updateHint();
    }

    // ----------------------------------------------------------------------
    // Range + levels
    // ----------------------------------------------------------------------

    private void rebuildRangeChoices() {
        int boundsLow = instrument.lowestPlayableWrittenMidi();
        int boundsHigh = instrument.highestPlayableWrittenMidi();
        List<Integer> notes = new ArrayList<>();
        for (int midi = boundsLow; midi <= boundsHigh; midi++) notes.add(midi);
        syncingRange = true;
        try {
            lowSelector.setValues(notes);
            highSelector.setValues(notes);
            syncRangeSelectors();
        } finally {
            syncingRange = false;
        }
    }

    private void syncRangeSelectors() {
        PrimaVistaRange range = settings.getPrimaVistaRange(instrument);
        int boundsLow = instrument.lowestPlayableWrittenMidi();
        int boundsHigh = instrument.highestPlayableWrittenMidi();
        int minSpan = PrimaVistaRange.MIN_SPAN_SEMITONES;
        syncingRange = true;
        try {
            lowSelector.setValue(range.lowMidi());
            highSelector.setValue(range.highMidi());
        } finally {
            syncingRange = false;
        }
        lowSelector.setArrowVisibility(
                range.lowMidi() > boundsLow,
                range.lowMidi() < boundsHigh - minSpan);
        highSelector.setArrowVisibility(
                range.highMidi() > boundsLow + minSpan,
                range.highMidi() < boundsHigh);
    }

    private void changeRangeLow(int low) {
        if (syncingRange) return;
        int boundsLow = instrument.lowestPlayableWrittenMidi();
        int boundsHigh = instrument.highestPlayableWrittenMidi();
        PrimaVistaRange current = settings.getPrimaVistaRange(instrument);
        applyPrimaVistaRange(current.withLow(low, boundsLow, boundsHigh));
    }

    private void changeRangeHigh(int high) {
        if (syncingRange) return;
        int boundsLow = instrument.lowestPlayableWrittenMidi();
        int boundsHigh = instrument.highestPlayableWrittenMidi();
        PrimaVistaRange current = settings.getPrimaVistaRange(instrument);
        applyPrimaVistaRange(current.withHigh(high, boundsLow, boundsHigh));
    }

    private void applyPrimaVistaRange(PrimaVistaRange range) {
        settings.setPrimaVistaRange(range.lowMidi(), range.highMidi());
        syncRangeSelectors();
        refresh();
        onRangeChanged.run();
    }

    private List<LevelEntry> buildLevels() {
        PrimaVistaRange range = settings.getPrimaVistaRange(instrument);
        List<LevelEntry> levels = new ArrayList<>();
        for (PrimaVistaLevel level : PrimaVistaLevel.values()) {
            Random previewRandom = new Random(0x5052494d41L + level.ordinal());
            Exercise preview = PrimaVistaGenerator.generate(level, range, previewRandom);
            levels.add(new LevelEntry(level, preview));
        }
        return levels;
    }

    private void rebuildGrid() {
        levelGrid.getChildren().clear();
        tileButtons.clear();
        for (int i = 0; i < currentLevels.size(); i++) {
            Button tile = buildTile(currentLevels.get(i), i);
            tileButtons.add(tile);
            levelGrid.add(tile, i % COLUMNS, i / COLUMNS);
        }
        updateSelectionStyles();
        updatePreview();
    }

    private Button buildTile(LevelEntry entry, int index) {
        PrimaVistaLevel level = entry.level();
        Exercise exercise = entry.preview();
        int progress = clampPercent(progressPercent.applyAsInt(level.id()));
        Button tile = new Button();
        tile.getStyleClass().add("level-tile");
        tile.setFocusTraversable(false);
        tile.setMinSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setPrefSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setMaxSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setAccessibleText("Level " + (index + 1) + ", " + level.title()
                + ", " + progress + " percent complete");
        tile.setTooltip(new Tooltip(level.title() + "\n" + exercise.summaryLine()));

        Label number = label(Integer.toString(index + 1), "level-number");
        Label percent = label(progress > 0 ? progress + "%" : "", "level-percent");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(number, gap, percent);
        header.setAlignment(Pos.CENTER_LEFT);

        LevelScorePreview scorePreview = new LevelScorePreview(exercise, TILE_WIDTH - 20, 32);

        Label title = label(level.title(), "level-title");
        title.setWrapText(true);
        title.setMaxWidth(TILE_WIDTH - 18);
        title.setMinHeight(30);
        title.setAlignment(Pos.CENTER_LEFT);

        StackPane progressTrack = buildProgressTrack(progress);
        Region filler = new Region();
        VBox.setVgrow(filler, Priority.ALWAYS);

        VBox body = new VBox(4, header, scorePreview, title, filler, progressTrack);
        body.setAlignment(Pos.TOP_LEFT);
        body.setPrefWidth(TILE_WIDTH - 18);
        body.setMaxWidth(TILE_WIDTH - 18);
        body.setPrefHeight(TILE_HEIGHT - 19);
        body.setMaxHeight(TILE_HEIGHT - 19);
        tile.setGraphic(body);

        tile.setOnMouseEntered(e -> selectLevel(index));
        tile.setOnAction(e -> {
            selectLevel(index);
            onChoose.accept(level);
        });
        return tile;
    }

    private StackPane buildProgressTrack(int progress) {
        StackPane track = new StackPane();
        track.getStyleClass().add("level-progress-track");
        track.setAlignment(Pos.CENTER_LEFT);
        track.setMinHeight(5);
        track.setPrefHeight(5);
        track.setMaxHeight(5);
        track.setPrefWidth(TILE_WIDTH - 20);
        track.setMaxWidth(TILE_WIDTH - 20);

        Region fill = new Region();
        fill.getStyleClass().add("level-progress-fill");
        fill.setMinHeight(5);
        fill.setPrefHeight(5);
        fill.setMaxHeight(5);
        fill.setMaxWidth(Region.USE_PREF_SIZE);
        fill.prefWidthProperty().bind(track.widthProperty().multiply(progress / 100.0));
        track.getChildren().add(fill);
        return track;
    }

    private void selectLevel(int index) {
        if (currentLevels.isEmpty()) return;
        selectedIndex = Math.floorMod(index, currentLevels.size());
        updateSelectionStyles();
        updatePreview();
    }

    private void updateSelectionStyles() {
        for (int i = 0; i < tileButtons.size(); i++) {
            Button tile = tileButtons.get(i);
            boolean selected = i == selectedIndex;
            if (selected && !tile.getStyleClass().contains("selected")) {
                tile.getStyleClass().add("selected");
            } else if (!selected) {
                tile.getStyleClass().remove("selected");
            }
        }
    }

    private void updatePreview() {
        if (currentLevels.isEmpty()) return;
        LevelEntry entry = currentLevels.get(selectedIndex);
        PrimaVistaLevel level = entry.level();
        int progress = clampPercent(progressPercent.applyAsInt(level.id()));
        PrimaVistaRange range = settings.getPrimaVistaRange(instrument);
        previewTitle.setText("Level " + (selectedIndex + 1) + "  \u00B7  " + level.title());
        previewMeta.setText(UiFormatting.writtenNoteLabel(range.lowMidi()) + "\u2013"
                + UiFormatting.writtenNoteLabel(range.highMidi())
                + "  \u00B7  " + PrimaVistaGenerator.MEASURE_COUNT + " bars"
                + "  \u00B7  quarter notes  \u00B7  random every run");
        if (progress <= 0) {
            previewProgress.setText("Not started yet \u2014 press Enter to play this level");
        } else if (progress >= 100) {
            previewProgress.setText("Completed \u2014 best score 100% of maximum (max "
                    + primaVistaMaxScore() + " points)");
        } else {
            previewProgress.setText("Best score " + progress + "% of maximum (max "
                    + primaVistaMaxScore() + " points)");
        }
    }

    private static long primaVistaMaxScore() {
        return Math.round(ScoringEngine.maxScore(Difficulty.EASY,
                PrimaVistaGenerator.TOTAL_NOTES)) + PrimaVistaTimeBonus.MAX_BONUS;
    }

    // ----------------------------------------------------------------------
    // Keyboard navigation
    // ----------------------------------------------------------------------

    private void handleKeyPressed(KeyEvent event) {
        if (!isVisible() || event.isMetaDown() || event.isControlDown() || event.isAltDown()) {
            return;
        }
        KeyCode code = event.getCode();
        if (code == KeyCode.ESCAPE) {
            onBack.run();
            event.consume();
            return;
        }
        if (lowSelector.isFocused()) {
            if (code == KeyCode.TAB || code == KeyCode.DOWN) {
                highSelector.requestFocus();
                event.consume();
            } else if (code == KeyCode.UP) {
                levelGrid.requestFocus();
                event.consume();
            }
            return;
        }
        if (highSelector.isFocused()) {
            if (code == KeyCode.TAB || code == KeyCode.DOWN) {
                levelGrid.requestFocus();
                event.consume();
            } else if (code == KeyCode.UP) {
                lowSelector.requestFocus();
                event.consume();
            }
            return;
        }
        switch (code) {
            case LEFT -> {
                selectLevel(move(selectedIndex, currentLevels.size(), COLUMNS, -1, 0));
                event.consume();
            }
            case RIGHT -> {
                selectLevel(move(selectedIndex, currentLevels.size(), COLUMNS, 1, 0));
                event.consume();
            }
            case UP, DOWN -> {
                selectLevel(move(selectedIndex, currentLevels.size(), COLUMNS, 0, 1));
                event.consume();
            }
            case TAB -> {
                lowSelector.requestFocus();
                event.consume();
            }
            case ENTER, SPACE -> {
                if (!currentLevels.isEmpty()) {
                    onChoose.accept(currentLevels.get(selectedIndex).level());
                }
                event.consume();
            }
            default -> { }
        }
    }

    static int move(int current, int count, int columns, int dx, int dy) {
        if (count <= 0 || columns <= 0) return 0;
        if (current < 0 || current >= count) current = 0;
        if (dx != 0) {
            int row = current / columns;
            int rowStart = row * columns;
            int rowLength = Math.min(columns, count - rowStart);
            int col = Math.floorMod(current - rowStart + dx, columns);
            if (col >= rowLength) col = dx > 0 ? 0 : rowLength - 1;
            return rowStart + col;
        }
        int rows = (count + columns - 1) / columns;
        int row = Math.floorMod(current / columns + dy, rows);
        int next = row * columns + current % columns;
        return Math.min(next, count - 1);
    }

    private void updateHint() {
        if (lowSelector.isFocused()) {
            hintLabel.setText("\u2190 \u2192  Lowest note    Tab  Highest note    Esc  Back");
        } else if (highSelector.isFocused()) {
            hintLabel.setText("\u2190 \u2192  Highest note    Tab  Register    Esc  Back");
        } else {
            hintLabel.setText("\u2190 \u2192  Register    Tab  Note range    Enter  Play    Esc  Back");
        }
    }

    private static int clampPercent(int value) {
        return Math.max(0, Math.min(100, value));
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
