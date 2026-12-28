package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseCatalog;
import com.learn2playmusic.core.exercise.ExerciseFamily;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.Main;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * Angry-Birds-style exercise library opened from the main menu: choose an
 * exercise type with the arrow selector, then pick a numbered level tile.
 * Tiles show a small staff sketch of the level and a progress bar for the
 * furthest point the player has reached in it.
 */
public final class ExerciseMenuView extends StackPane {

    static final int COLUMNS = 4;
    private static final double TILE_WIDTH = 146;
    private static final double TILE_HEIGHT = 136;
    private static final double TILE_GAP = 10;
    private static final int MAX_VISIBLE_ROWS = 3;

    private final Runnable onBack;
    private final Consumer<Exercise> onChoose;
    private final Consumer<Difficulty> onDifficultyChanged;
    private final ToIntFunction<String> progressPercent;
    private final PracticeRoomBackdrop backdrop = new PracticeRoomBackdrop();
    private final ArrowSelector<ExerciseFamily> familySelector;
    private final ArrowSelector<Difficulty> difficultySelector;
    private final Label familyDescription = label("", "exercise-family-description");
    private final GridPane levelGrid = new GridPane();
    private final ScrollPane gridScroll = new ScrollPane(levelGrid);
    private final List<Button> tileButtons = new ArrayList<>();
    private final Label previewTitle = label("", "exercise-preview-title");
    private final Label previewMeta = label("", "exercise-preview-meta");
    private final Label previewProgress = label("", "exercise-preview-progress");
    private final Label hintLabel = label("", "menu-hint");
    private final Map<String, Integer> lastSelectedByFamily = new HashMap<>();

    private ExerciseFamily currentFamily;
    private List<Exercise> currentLevels = List.of();
    private int selectedIndex;

    public ExerciseMenuView(Consumer<Exercise> onChoose, Runnable onBack,
                            Consumer<Difficulty> onDifficultyChanged,
                            ToIntFunction<String> progressPercent) {
        this.onChoose = onChoose != null ? onChoose : exercise -> { };
        this.onBack = onBack != null ? onBack : () -> { };
        this.onDifficultyChanged = onDifficultyChanged != null
                ? onDifficultyChanged : difficulty -> { };
        this.progressPercent = progressPercent != null ? progressPercent : id -> 0;

        getStyleClass().add("exercise-menu");
        setFocusTraversable(true);
        Rectangle clip = new Rectangle();
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        familySelector = new ArrowSelector<>("EXERCISE TYPE",
                ExerciseCatalog.families(), ExerciseFamily::title, 272);
        familySelector.setOnChanged(this::showFamily);
        familySelector.focusedProperty().addListener((obs, oldV, newV) -> updateHint());

        difficultySelector = new ArrowSelector<>("DIFFICULTY",
                List.of(Difficulty.values()), UiChoices::difficultyLabel, 272);
        difficultySelector.setOnChanged(difficulty -> {
            backdrop.applyDifficulty(difficulty, true);
            this.onDifficultyChanged.accept(difficulty);
        });
        difficultySelector.focusedProperty().addListener((obs, oldV, newV) -> updateHint());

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

        familyDescription.setWrapText(true);
        familyDescription.setMaxWidth(622);

        VBox preview = new VBox(4, previewTitle, previewMeta, previewProgress);
        preview.getStyleClass().add("exercise-preview");

        Label kicker = label("EXERCISE LIBRARY", "menu-kicker");
        Label title = label("Choose a level", "menu-title");
        Label subtitle = label("Pick an exercise type, then choose a level from the grid.",
                "menu-subtitle");

        ScreenBackButton backBtn = new ScreenBackButton("Main menu", this.onBack);
        backBtn.setFocusTraversable(false);

        HBox footerRow = new HBox(14, hintLabel);
        footerRow.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(kicker, title, subtitle,
                spacer(16), familySelector, spacer(8), difficultySelector, familyDescription,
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

        showFamily(ExerciseCatalog.families().get(0));
        updateHint();
    }

    // ----------------------------------------------------------------------
    // Public API
    // ----------------------------------------------------------------------

    public void setInstrument(TransposingInstrument instrument) {
        backdrop.setInstrument(instrument);
    }

    public void setDifficulty(Difficulty difficulty) {
        if (difficulty == null) return;
        difficultySelector.setValue(difficulty);
        backdrop.applyDifficulty(difficulty, false);
    }

    /** Open the family containing the currently selected exercise and highlight its level. */
    public void focusExercise(String exerciseId) {
        if (exerciseId == null) return;
        for (ExerciseFamily family : ExerciseCatalog.families()) {
            for (int i = 0; i < family.levels().size(); i++) {
                if (family.levels().get(i).id().equals(exerciseId)) {
                    if (currentFamily != family) {
                        familySelector.setValue(family);
                        showFamily(family);
                    }
                    selectLevel(i);
                    return;
                }
            }
        }
    }

    /** Re-read progress bars after returning from a practice run. */
    public void refresh() {
        if (currentFamily == null) return;
        selectedIndex = Math.min(selectedIndex, currentLevels.size() - 1);
        rebuildGrid();
    }

    /** Give keyboard focus to the level grid when the library is shown. */
    public void requestLibraryFocus() {
        levelGrid.requestFocus();
        Platform.runLater(levelGrid::requestFocus);
        updateHint();
    }

    // ----------------------------------------------------------------------
    // Family + level rendering
    // ----------------------------------------------------------------------

    private void showFamily(ExerciseFamily family) {
        currentFamily = family;
        currentLevels = family.levels();
        familyDescription.setText(family.description());
        selectedIndex = Math.min(
                lastSelectedByFamily.getOrDefault(family.id(), 0),
                currentLevels.size() - 1);
        rebuildGrid();
    }

    private void rebuildGrid() {
        levelGrid.getChildren().clear();
        tileButtons.clear();
        for (int i = 0; i < currentLevels.size(); i++) {
            Button tile = buildTile(currentLevels.get(i), i);
            tileButtons.add(tile);
            levelGrid.add(tile, i % COLUMNS, i / COLUMNS);
        }
        int rows = (currentLevels.size() + COLUMNS - 1) / COLUMNS;
        int visibleRows = Math.max(1, Math.min(rows, MAX_VISIBLE_ROWS));
        double viewportHeight = visibleRows * TILE_HEIGHT
                + (visibleRows - 1) * TILE_GAP + 8;
        gridScroll.setPrefViewportHeight(viewportHeight);
        gridScroll.setMaxHeight(viewportHeight + 4);
        updateSelectionStyles();
        updatePreview();
    }

    private Button buildTile(Exercise exercise, int index) {
        int progress = clampPercent(progressPercent.applyAsInt(exercise.id()));
        Button tile = new Button();
        tile.getStyleClass().add("level-tile");
        tile.setFocusTraversable(false);
        tile.setMinSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setPrefSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setMaxSize(TILE_WIDTH, TILE_HEIGHT);
        tile.setAccessibleText("Level " + (index + 1) + ", " + exercise.title()
                + ", " + progress + " percent complete");
        tile.setTooltip(new Tooltip(exercise.title() + "\n" + exercise.summaryLine()));

        Label number = label(Integer.toString(index + 1), "level-number");
        Label percent = label(progress > 0 ? progress + "%" : "", "level-percent");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox header = new HBox(number, gap, percent);
        header.setAlignment(Pos.CENTER_LEFT);

        LevelScorePreview scorePreview = new LevelScorePreview(
                exercise, TILE_WIDTH - 20, 32);

        Label title = label(exercise.title(), "level-title");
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
            chooseSelected();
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
        if (currentFamily != null) {
            lastSelectedByFamily.put(currentFamily.id(), selectedIndex);
        }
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
        Exercise exercise = currentLevels.get(selectedIndex);
        int progress = clampPercent(progressPercent.applyAsInt(exercise.id()));
        previewTitle.setText("Level " + (selectedIndex + 1) + "  \u00B7  " + exercise.title());
        previewMeta.setText(exercise.summaryLine());
        if (progress <= 0) {
            previewProgress.setText("Not started yet \u2014 press Enter to play this level");
        } else if (progress >= 100) {
            previewProgress.setText("Completed \u2014 100% of the exercise reached");
        } else {
            int reached = Math.max(1, (int) Math.round(exercise.noteCount() * progress / 100.0));
            previewProgress.setText("Best progress " + progress + "% \u00B7 "
                    + reached + " of " + exercise.noteCount() + " notes reached");
        }
    }

    private void chooseSelected() {
        if (currentLevels.isEmpty()) return;
        onChoose.accept(currentLevels.get(selectedIndex));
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
        if (familySelector.isFocused()) {
            if (code == KeyCode.TAB || code == KeyCode.DOWN) {
                difficultySelector.requestFocus();
                event.consume();
            }
            // Left/Right are handled by the ArrowSelector itself.
            return;
        }
        if (difficultySelector.isFocused()) {
            if (code == KeyCode.TAB || code == KeyCode.DOWN) {
                levelGrid.requestFocus();
                event.consume();
            } else if (code == KeyCode.UP) {
                familySelector.requestFocus();
                event.consume();
            }
            // Left/Right are handled by the ArrowSelector itself.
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
            case UP -> {
                selectLevel(move(selectedIndex, currentLevels.size(), COLUMNS, 0, -1));
                event.consume();
            }
            case DOWN -> {
                selectLevel(move(selectedIndex, currentLevels.size(), COLUMNS, 0, 1));
                event.consume();
            }
            case TAB -> {
                familySelector.requestFocus();
                event.consume();
            }
            case ENTER, SPACE -> {
                chooseSelected();
                event.consume();
            }
            default -> { }
        }
    }

    /**
     * Move through a row-major grid with wrap-around. Left/Right wrap within
     * the current row (including a short last row); Up/Down wrap rows and clamp
     * to the last cell when the destination row has fewer columns.
     */
    static int move(int current, int count, int columns, int dx, int dy) {
        if (count <= 0 || columns <= 0) return 0;
        if (current < 0 || current >= count) current = 0;
        if (dx != 0) {
            int row = current / columns;
            int rowStart = row * columns;
            int rowLength = Math.min(columns, count - rowStart);
            int col = Math.floorMod(current - rowStart + dx, columns);
            if (col >= rowLength) {
                col = dx > 0 ? 0 : rowLength - 1;
            }
            return rowStart + col;
        }
        int rows = (count + columns - 1) / columns;
        int row = Math.floorMod(current / columns + dy, rows);
        int col = current % columns;
        int next = row * columns + col;
        return Math.min(next, count - 1);
    }

    private void updateHint() {
        if (familySelector.isFocused()) {
            hintLabel.setText("\u2190 \u2192  Exercise type    Tab  Difficulty    Esc  Back");
        } else if (difficultySelector.isFocused()) {
            hintLabel.setText("\u2190 \u2192  Difficulty    Tab  Levels    Esc  Back");
        } else {
            hintLabel.setText("\u2190 \u2191 \u2193 \u2192  Level    Tab  Options    Enter  Open    Esc  Back");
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
