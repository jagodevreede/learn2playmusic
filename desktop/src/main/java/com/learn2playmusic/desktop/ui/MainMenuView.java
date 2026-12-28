package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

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

    /** Position of the hidden Resume entry directly beneath Load custom. */
    private static final int RESUME_ITEM_INDEX = 3;
    /** Fixed width for the ellipsized sheet-name line so long names never widen the menu. */
    private static final double RESUME_SHEET_WIDTH = 320;

    private final Consumer<TransposingInstrument> onInstrumentChanged;
    private final Consumer<Difficulty> onDifficultyChanged;
    private final List<Item> items = new ArrayList<>();
    private final List<Button> itemButtons = new ArrayList<>();
    private final PracticeRoomBackdrop backdrop = new PracticeRoomBackdrop();
    private Button resumeButton;
    private Label resumeSheetLabel;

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
                        Runnable onResumeCustom,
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
        items.add(new Item("\u21B3 Resume", nonNull(onResumeCustom)));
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
            if (i == RESUME_ITEM_INDEX) {
                resumeButton = button;
                button.getStyleClass().add("resume-item");
                button.setText(null);
                Label resumeTitle = label("\u21B3 Resume", "resume-title");
                resumeSheetLabel = label("", "resume-sheet");
                resumeSheetLabel.setMinWidth(Region.USE_PREF_SIZE);
                resumeSheetLabel.setPrefWidth(RESUME_SHEET_WIDTH);
                resumeSheetLabel.setMaxWidth(RESUME_SHEET_WIDTH);
                resumeSheetLabel.setWrapText(false);
                resumeSheetLabel.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
                VBox resumeGraphic = new VBox(1, resumeTitle, resumeSheetLabel);
                resumeGraphic.setAlignment(Pos.CENTER_LEFT);
                button.setGraphic(resumeGraphic);
                button.setAlignment(Pos.CENTER_LEFT);
                button.setVisible(false);
                button.setManaged(false);
            }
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

    /**
     * Show or hide the Resume entry directly beneath Load custom.
     *
     * @param sheetName filename shown beneath the Resume label (extension trimmed)
     * @param detail    tooltip/accessible description with the full filename/path
     */
    public void setResumeAvailable(boolean available, String sheetName, String detail) {
        if (resumeButton == null) return;
        resumeButton.setVisible(available);
        resumeButton.setManaged(available);
        if (available) {
            String displayName = displaySheetName(sheetName);
            resumeSheetLabel.setText(displayName);
            String tooltipText = detail != null && !detail.isBlank() ? detail
                    : "Reopen \"" + (sheetName == null ? "" : sheetName)
                            + "\" from the beginning";
            resumeButton.setTooltip(new Tooltip(tooltipText));
            resumeButton.setAccessibleText("Resume, " + displayName + ", " + tooltipText);
        } else {
            resumeSheetLabel.setText("");
            resumeButton.setTooltip(null);
            resumeButton.setAccessibleText("Resume");
        }
        if (!available && selectedIndex == RESUME_ITEM_INDEX) {
            select(RESUME_ITEM_INDEX);
        }
    }

    public boolean isResumeAvailable() {
        return resumeButton != null && resumeButton.isVisible();
    }

    /** Sheet name shown under Resume with a trailing .xml/.mxl extension removed. */
    static String displaySheetName(String fileName) {
        if (fileName == null) return "";
        String name = fileName.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".xml") || lower.endsWith(".mxl")) {
            String stem = name.substring(0, name.length() - 4);
            return stem.isEmpty() ? name : stem;
        }
        return name;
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

    private boolean[] itemVisibility() {
        boolean[] visible = new boolean[itemButtons.size()];
        for (int i = 0; i < visible.length; i++) {
            Button button = itemButtons.get(i);
            visible[i] = button.isVisible() && button.isManaged();
        }
        return visible;
    }

    /** Next visible item from {@code from} in direction {@code step}, or -1. */
    static int nextVisibleIndex(boolean[] visible, int from, int step) {
        if (visible == null || visible.length == 0) return -1;
        int direction = step < 0 ? -1 : 1;
        int index = Math.floorMod(from, visible.length);
        for (int k = 0; k < visible.length; k++) {
            index = Math.floorMod(index + direction, visible.length);
            if (visible[index]) return index;
        }
        return -1;
    }

    private void select(int index) {
        if (itemButtons.isEmpty()) return;
        boolean[] visible = itemVisibility();
        int candidate = Math.floorMod(index, itemButtons.size());
        if (!visible[candidate]) {
            candidate = nextVisibleIndex(visible, candidate, 1);
        }
        if (candidate < 0) return;
        selectedIndex = candidate;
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

    private void moveSelection(int delta) {
        int next = nextVisibleIndex(itemVisibility(), selectedIndex, delta);
        if (next >= 0) select(next);
    }

    private void activateSelected() {
        if (selectedIndex >= 0 && selectedIndex < itemButtons.size()) {
            Button button = itemButtons.get(selectedIndex);
            if (button.isVisible() && button.isManaged()) {
                button.fire();
            }
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        if (!isVisible() || event.isMetaDown() || event.isControlDown() || event.isAltDown()) {
            return;
        }
        KeyCode code = event.getCode();
        switch (code) {
            case UP -> {
                moveSelection(-1);
                event.consume();
            }
            case DOWN -> {
                moveSelection(1);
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
