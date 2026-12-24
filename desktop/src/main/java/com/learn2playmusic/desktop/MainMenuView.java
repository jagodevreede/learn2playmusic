package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Game-style main menu shown at launch.
 *
 * <p>The background is a cozy practice-room illustration selected by the
 * instrument chosen in the selector row. Switching instruments fades the new
 * room in over the old one and persists the choice through the shared
 * {@link TransposingInstrument} setting (also used by the tuner's written-pitch
 * display and playable-range filter). Difficulty adds a subtle color grade
 * (warm golden for Easy, neutral for Medium, cool and moody for Hard) using
 * the shared {@link PracticeRoomBackdrop}.
 *
 * <p>Keyboard: Up/Down selects a menu entry, Left/Right switches the
 * instrument (or whichever selector has Tab focus), Tab moves between the
 * instrument and difficulty rows, and Enter/Space activates the selected
 * entry. Mouse hover selects entries too.
 */
public final class MainMenuView extends StackPane {

    private record Item(String label, Runnable action) { }

    /** Brightness/saturation/contrast grade applied to the room image. */
    record DifficultyGrade(double brightness, double saturation, double contrast) { }

    private final Consumer<TransposingInstrument> onInstrumentChanged;
    private final Consumer<Difficulty> onDifficultyChanged;
    private final List<Item> items = new ArrayList<>();
    private final List<Button> itemButtons = new ArrayList<>();
    private final PracticeRoomBackdrop backdrop = new PracticeRoomBackdrop();

    private final ArrowSelector<TransposingInstrument> instrumentSelector;
    private final ArrowSelector<Difficulty> difficultySelector;
    private final Label statusLabel = new Label();

    private TransposingInstrument instrument;
    private int selectedIndex = 0;

    public MainMenuView(TransposingInstrument initialInstrument,
                        Difficulty initialDifficulty,
                        Consumer<TransposingInstrument> onInstrumentChanged,
                        Consumer<Difficulty> onDifficultyChanged,
                        Runnable onSelectExercise,
                        Runnable onPrimaVista,
                        Runnable onLoadCustom,
                        Runnable onSettings,
                        Runnable onTuner,
                        Runnable onExit) {
        this.onInstrumentChanged = onInstrumentChanged != null
                ? onInstrumentChanged : chosen -> { };
        this.onDifficultyChanged = onDifficultyChanged != null
                ? onDifficultyChanged : chosen -> { };

        getStyleClass().add("main-menu");
        setFocusTraversable(true);
        Rectangle clip = new Rectangle();
        clip.setArcWidth(36);
        clip.setArcHeight(36);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        items.add(new Item("Select exercise", nonNull(onSelectExercise)));
        items.add(new Item("Prima Vista", nonNull(onPrimaVista)));
        items.add(new Item("Load custom", nonNull(onLoadCustom)));
        items.add(new Item("Settings", nonNull(onSettings)));
        items.add(new Item("Tuner", nonNull(onTuner)));
        items.add(new Item("Exit", nonNull(onExit)));

        instrumentSelector = new ArrowSelector<>("INSTRUMENT",
                List.of(TransposingInstrument.values()),
                TransposingInstrument::displayName, 272);
        instrumentSelector.setOnChanged(next -> {
            instrument = next;
            backdrop.setInstrument(next);
            this.onInstrumentChanged.accept(next);
        });

        Difficulty initialLook = initialDifficulty != null
                ? initialDifficulty : Difficulty.EASY;
        difficultySelector = new ArrowSelector<>("DIFFICULTY",
                List.of(Difficulty.values()), UiChoices::difficultyLabel, 272);
        difficultySelector.setValue(initialLook);
        difficultySelector.setOnChanged(difficulty -> {
            backdrop.applyDifficulty(difficulty, true);
            this.onDifficultyChanged.accept(difficulty);
        });

        Region scrim = new Region();
        scrim.getStyleClass().add("main-menu-scrim");
        scrim.setMouseTransparent(true);

        VBox content = buildContent();
        StackPane.setAlignment(content, Pos.CENTER_LEFT);

        getChildren().addAll(backdrop, scrim, content);
        select(0);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);

        backdrop.applyDifficulty(initialLook, false);
        setInstrument(initialInstrument != null
                ? initialInstrument : TransposingInstrument.DEFAULT);
    }

    private static Runnable nonNull(Runnable action) {
        return action != null ? action : () -> { };
    }

    private VBox buildContent() {
        Label kicker = label("PRACTICE STUDIO", "menu-kicker");
        Label title = label("Learn2Play Music", "menu-title");
        Label subtitle = label("Pick an exercise, load a score, or tune up.", "menu-subtitle");

        VBox menuItems = new VBox(4);
        menuItems.getStyleClass().add("menu-items");
        menuItems.setMaxWidth(396);
        menuItems.setPrefWidth(396);
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            Item item = items.get(i);
            Button button = new Button(item.label());
            button.getStyleClass().add("menu-item");
            button.setFocusTraversable(false);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setAlignment(Pos.CENTER_LEFT);
            button.setOnMouseEntered(e -> select(index));
            button.setOnAction(e -> {
                select(index);
                item.action().run();
            });
            itemButtons.add(button);
            menuItems.getChildren().add(button);
        }

        Label hint = label("\u2191 \u2193  Navigate    \u2190 \u2192  Adjust    Tab  Switch field    Enter  Select",
                "menu-hint");

        statusLabel.getStyleClass().add("menu-status");
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);

        VBox content = new VBox(kicker, title, subtitle,
                spacer(26), instrumentSelector, spacer(8), difficultySelector,
                spacer(18), menuItems, spacer(20), statusLabel, spacer(12), hint);
        content.getStyleClass().add("main-menu-content");
        content.setAlignment(Pos.CENTER_LEFT);
        content.setMaxWidth(Region.USE_PREF_SIZE);
        content.setFillWidth(false);
        return content;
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

    // ----------------------------------------------------------------------
    // Instrument / difficulty selection
    // ----------------------------------------------------------------------

    /** Show an instrument without firing the settings callback. */
    public void setInstrument(TransposingInstrument newInstrument) {
        if (newInstrument == null || newInstrument == instrument) return;
        instrument = newInstrument;
        instrumentSelector.setValue(newInstrument);
        backdrop.setInstrument(newInstrument);
    }

    public TransposingInstrument getInstrument() {
        return instrument;
    }

    /** Programmatically show a difficulty without firing the change callback. */
    public void setDifficulty(Difficulty newDifficulty) {
        if (newDifficulty == null || newDifficulty == difficultySelector.getValue()) return;
        difficultySelector.setValue(newDifficulty);
        backdrop.applyDifficulty(newDifficulty, true);
    }

    public Difficulty getDifficulty() {
        return difficultySelector.getValue();
    }

    // ----------------------------------------------------------------------
    // Shared backdrop helpers (kept here for the main-menu tests/callers)
    // ----------------------------------------------------------------------

    static String tintStyleClass(Difficulty difficulty) {
        return PracticeRoomBackdrop.tintStyleClass(difficulty);
    }

    static DifficultyGrade gradeFor(Difficulty difficulty) {
        PracticeRoomBackdrop.DifficultyGrade grade = PracticeRoomBackdrop.gradeFor(difficulty);
        return new DifficultyGrade(grade.brightness(), grade.saturation(), grade.contrast());
    }

    /** Classpath resource of the room artwork matching an instrument. */
    static String backgroundResource(TransposingInstrument inst) {
        return PracticeRoomBackdrop.backgroundResource(inst);
    }

    static Rectangle2D coverViewport(double imageWidth, double imageHeight,
                                     double viewWidth, double viewHeight) {
        return PracticeRoomBackdrop.coverViewport(
                imageWidth, imageHeight, viewWidth, viewHeight);
    }

    // ----------------------------------------------------------------------
    // Menu navigation
    // ----------------------------------------------------------------------

    private void select(int index) {
        if (itemButtons.isEmpty()) return;
        selectedIndex = Math.floorMod(index, itemButtons.size());
        for (int i = 0; i < itemButtons.size(); i++) {
            Button button = itemButtons.get(i);
            boolean selected = i == selectedIndex;
            if (selected && !button.getStyleClass().contains("selected")) {
                button.getStyleClass().add("selected");
            } else if (!selected) {
                button.getStyleClass().remove("selected");
            }
        }
    }

    private void activateSelected() {
        if (selectedIndex >= 0 && selectedIndex < itemButtons.size()) {
            itemButtons.get(selectedIndex).fire();
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        if (!isVisible() || event.isMetaDown() || event.isControlDown() || event.isAltDown()) {
            return;
        }
        KeyCode code = event.getCode();
        switch (code) {
            case UP -> {
                select(selectedIndex - 1);
                event.consume();
            }
            case DOWN -> {
                select(selectedIndex + 1);
                event.consume();
            }
            case LEFT, RIGHT -> {
                if (event.getTarget() == instrumentSelector || event.getTarget() == difficultySelector
                        || instrumentSelector.isFocused() || difficultySelector.isFocused()) {
                    return;
                }
                if (code == KeyCode.LEFT) instrumentSelector.previous();
                else instrumentSelector.next();
                event.consume();
            }
            case ENTER, SPACE -> {
                activateSelected();
                event.consume();
            }
            default -> { }
        }
    }

    /** Return keyboard focus to the menu (e.g. after returning from a sub-screen). */
    public void requestMenuFocus() {
        requestFocus();
        Platform.runLater(this::requestFocus);
    }

    public void setStatus(String text) {
        boolean show = text != null && !text.isBlank();
        statusLabel.setText(show ? text : "");
        statusLabel.setVisible(show);
        statusLabel.setManaged(show);
    }
}
