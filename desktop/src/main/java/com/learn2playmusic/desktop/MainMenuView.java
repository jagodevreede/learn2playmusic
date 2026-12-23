package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.net.URL;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Game-style main menu shown at launch.
 *
 * <p>The background is a cozy practice-room illustration selected by the
 * instrument chosen in the selector row. Switching instruments fades the new
 * room in over the old one and persists the choice through the shared
 * {@link TransposingInstrument} setting (also used by the tuner's written-pitch
 * display and playable-range filter). Difficulty adds a subtle color grade
 * (warm golden for Easy, neutral for Medium, cool and moody for Hard) by
 * animating a gradient overlay and a {@link ColorAdjust} effect rather than
 * swapping in separate artwork.
 *
 * <p>Keyboard: Up/Down selects a menu entry, Left/Right switches the
 * instrument (or whichever selector has Tab focus), Tab moves between the
 * instrument and difficulty rows, and Enter/Space activates the selected
 * entry. Mouse hover selects entries too.
 */
public final class MainMenuView extends StackPane {

    static final String BACKGROUND_DIR = "/com/learn2playmusic/desktop/backgrounds/";
    static final String FALLBACK_BACKGROUND = BACKGROUND_DIR + "base-loft-muse-scaled.jpg";

    private static final Duration CROSSFADE = Duration.millis(260);
    private static final List<String> TINT_STYLE_CLASSES =
            List.of("tint-easy", "tint-medium", "tint-hard");

    private record Item(String label, Runnable action) { }

    /** Brightness/saturation/contrast grade applied to the room image. */
    record DifficultyGrade(double brightness, double saturation, double contrast) { }

    private final Consumer<TransposingInstrument> onInstrumentChanged;
    private final Consumer<Difficulty> onDifficultyChanged;
    private final List<Item> items = new ArrayList<>();
    private final List<Button> itemButtons = new ArrayList<>();
    private final Map<TransposingInstrument, Image> imageCache =
            new EnumMap<>(TransposingInstrument.class);

    private final ImageView shownBackground = new ImageView();
    private final ImageView fadingBackground = new ImageView();
    private final Pane backgroundLayer = new Pane(shownBackground, fadingBackground);
    private final ColorAdjust backgroundEffect = new ColorAdjust();
    private final Region shownTint = new Region();
    private final Region fadingTint = new Region();
    private final StackPane tintLayer = new StackPane(shownTint, fadingTint);
    private final ArrowSelector<TransposingInstrument> instrumentSelector;
    private final ArrowSelector<Difficulty> difficultySelector;
    private final Label statusLabel = new Label();

    private FadeTransition fade;
    private Timeline tintTimeline;
    private Difficulty tintFadingDifficulty;
    private TransposingInstrument instrument;
    private int selectedIndex = 0;

    public MainMenuView(TransposingInstrument initialInstrument,
                        Difficulty initialDifficulty,
                        Consumer<TransposingInstrument> onInstrumentChanged,
                        Consumer<Difficulty> onDifficultyChanged,
                        Runnable onSelectExercise,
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
        items.add(new Item("Load custom", nonNull(onLoadCustom)));
        items.add(new Item("Settings", nonNull(onSettings)));
        items.add(new Item("Tuner", nonNull(onTuner)));
        items.add(new Item("Exit", nonNull(onExit)));

        backgroundLayer.getStyleClass().add("main-menu-backgrounds");
        backgroundLayer.setMouseTransparent(true);
        for (ImageView view : List.of(shownBackground, fadingBackground)) {
            view.setPreserveRatio(false);
            view.setSmooth(true);
            view.fitWidthProperty().bind(backgroundLayer.widthProperty());
            view.fitHeightProperty().bind(backgroundLayer.heightProperty());
        }
        shownBackground.setOpacity(1);
        fadingBackground.setOpacity(0);
        backgroundLayer.widthProperty().addListener((obs, oldV, newV) -> updateViewports());
        backgroundLayer.heightProperty().addListener((obs, oldV, newV) -> updateViewports());
        backgroundLayer.setEffect(backgroundEffect);

        tintLayer.setMouseTransparent(true);
        shownTint.getStyleClass().add("menu-difficulty-tint");
        fadingTint.getStyleClass().add("menu-difficulty-tint");

        instrumentSelector = new ArrowSelector<>("INSTRUMENT",
                List.of(TransposingInstrument.values()),
                TransposingInstrument::displayName, 272);
        instrumentSelector.setOnChanged(next -> {
            instrument = next;
            showBackgroundFor(next);
            onInstrumentChanged.accept(next);
        });

        Difficulty initialLook = initialDifficulty != null
                ? initialDifficulty : Difficulty.EASY;
        difficultySelector = new ArrowSelector<>("DIFFICULTY",
                List.of(Difficulty.values()), UiChoices::difficultyLabel, 272);
        difficultySelector.setValue(initialLook);
        difficultySelector.setOnChanged(difficulty -> {
            applyDifficultyLook(difficulty, true);
            this.onDifficultyChanged.accept(difficulty);
        });

        Region scrim = new Region();
        scrim.getStyleClass().add("main-menu-scrim");
        scrim.setMouseTransparent(true);

        VBox content = buildContent();
        StackPane.setAlignment(content, Pos.CENTER_LEFT);

        getChildren().addAll(backgroundLayer, tintLayer, scrim, content);
        select(0);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);

        applyDifficultyLook(initialLook, false);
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
    // Instrument selection
    // ----------------------------------------------------------------------

    /**
     * Show an instrument and fade its room background in. This is the
     * programmatic entry point (no settings callback is fired).
     */
    public void setInstrument(TransposingInstrument newInstrument) {
        if (newInstrument == null || newInstrument == instrument) return;
        instrument = newInstrument;
        instrumentSelector.setValue(newInstrument);
        showBackgroundFor(newInstrument);
    }

    public TransposingInstrument getInstrument() {
        return instrument;
    }

    /** Programmatically show a difficulty without firing the change callback. */
    public void setDifficulty(Difficulty newDifficulty) {
        if (newDifficulty == null || newDifficulty == difficultySelector.getValue()) return;
        difficultySelector.setValue(newDifficulty);
        applyDifficultyLook(newDifficulty, true);
    }

    public Difficulty getDifficulty() {
        return difficultySelector.getValue();
    }

    // ----------------------------------------------------------------------
    // Difficulty look (overlay tint + ColorAdjust grade)
    // ----------------------------------------------------------------------

    /** CSS class that carries the gradient tint for a difficulty. */
    static String tintStyleClass(Difficulty difficulty) {
        if (difficulty == null) return "tint-medium";
        return switch (difficulty) {
            case EASY -> "tint-easy";
            case MEDIUM -> "tint-medium";
            case HARD -> "tint-hard";
        };
    }

    /** Effect values for a difficulty; Medium stays completely ungraded. */
    static DifficultyGrade gradeFor(Difficulty difficulty) {
        if (difficulty == null) return new DifficultyGrade(0, 0, 0);
        return switch (difficulty) {
            case EASY -> new DifficultyGrade(0.07, 0.04, 0.0);
            case MEDIUM -> new DifficultyGrade(0, 0, 0);
            case HARD -> new DifficultyGrade(-0.12, -0.12, 0.06);
        };
    }

    private static void setTintStyle(Region region, Difficulty difficulty) {
        region.getStyleClass().removeAll(TINT_STYLE_CLASSES);
        region.getStyleClass().add(tintStyleClass(difficulty));
    }

    private void applyDifficultyLook(Difficulty difficulty, boolean animate) {
        Difficulty safe = difficulty == null ? Difficulty.EASY : difficulty;
        DifficultyGrade grade = gradeFor(safe);

        if (tintTimeline != null) {
            tintTimeline.stop();
            tintTimeline = null;
            if (tintFadingDifficulty != null) {
                // Snap the interrupted crossfade to its target before starting over.
                setTintStyle(shownTint, tintFadingDifficulty);
                shownTint.setOpacity(1);
                fadingTint.setOpacity(0);
                tintFadingDifficulty = null;
            }
        }

        if (!animate) {
            backgroundEffect.setBrightness(grade.brightness());
            backgroundEffect.setSaturation(grade.saturation());
            backgroundEffect.setContrast(grade.contrast());
            setTintStyle(shownTint, safe);
            shownTint.setOpacity(1);
            fadingTint.setOpacity(0);
            return;
        }

        setTintStyle(fadingTint, safe);
        tintFadingDifficulty = safe;
        fadingTint.setOpacity(0);
        fadingTint.toFront();

        Timeline timeline = new Timeline(new KeyFrame(CROSSFADE,
                new KeyValue(backgroundEffect.brightnessProperty(), grade.brightness()),
                new KeyValue(backgroundEffect.saturationProperty(), grade.saturation()),
                new KeyValue(backgroundEffect.contrastProperty(), grade.contrast()),
                new KeyValue(shownTint.opacityProperty(), 0.0),
                new KeyValue(fadingTint.opacityProperty(), 1.0)));
        timeline.setOnFinished(e -> {
            if (tintTimeline == timeline) tintTimeline = null;
            Difficulty applied = tintFadingDifficulty == null ? safe : tintFadingDifficulty;
            tintFadingDifficulty = null;
            setTintStyle(shownTint, applied);
            shownTint.setOpacity(1);
            fadingTint.setOpacity(0);
        });
        tintTimeline = timeline;
        timeline.play();
    }

    private void cycleInstrument(int delta) {
        if (delta < 0) instrumentSelector.previous();
        else instrumentSelector.next();
    }

    /** Classpath resource of the room artwork matching an instrument. */
    static String backgroundResource(TransposingInstrument inst) {
        if (inst == null) return FALLBACK_BACKGROUND;
        return switch (inst) {
            case BARITONE_SAX -> BACKGROUND_DIR + "instr-baritone-sax.jpg";
            case ALTO_SAX -> BACKGROUND_DIR + "instr-alto-sax.jpg";
            case TENOR_SAX -> BACKGROUND_DIR + "instr-tenor-sax.jpg";
            case SOPRANO_SAX -> BACKGROUND_DIR + "instr-soprano-sax.jpg";
            case CLARINET -> BACKGROUND_DIR + "instr-clarinet.jpg";
            case TRUMPET -> BACKGROUND_DIR + "instr-trumpet.jpg";
            case HORN -> BACKGROUND_DIR + "instr-french-horn.jpg";
            case CONCERT -> FALLBACK_BACKGROUND;
        };
    }

    private Image imageFor(TransposingInstrument inst) {
        Image cached = imageCache.get(inst);
        if (cached != null) return cached;
        URL url = MainMenuView.class.getResource(backgroundResource(inst));
        if (url == null) {
            url = MainMenuView.class.getResource(FALLBACK_BACKGROUND);
        }
        if (url == null) return null;
        Image image = new Image(url.toExternalForm(), false);
        if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
            return null;
        }
        imageCache.put(inst, image);
        return image;
    }

    private void showBackgroundFor(TransposingInstrument inst) {
        Image image = imageFor(inst);
        if (image == null) return;

        if (shownBackground.getImage() == null && fadingBackground.getOpacity() <= 0) {
            // First paint: no fade needed.
            shownBackground.setImage(image);
            updateViewport(shownBackground);
            return;
        }

        // Finish any in-flight crossfade first so rapid cycling never jumps back.
        if (fade != null) {
            fade.stop();
            Image previous = fadingBackground.getImage();
            if (previous != null) {
                shownBackground.setImage(previous);
                updateViewport(shownBackground);
            }
            fade = null;
        }

        fadingBackground.setImage(image);
        updateViewport(fadingBackground);
        fadingBackground.setOpacity(0);
        fadingBackground.toFront();

        FadeTransition transition = new FadeTransition(CROSSFADE, fadingBackground);
        transition.setFromValue(0);
        transition.setToValue(1);
        transition.setInterpolator(Interpolator.EASE_BOTH);
        transition.setOnFinished(e -> {
            shownBackground.setImage(image);
            updateViewport(shownBackground);
            shownBackground.setOpacity(1);
            fadingBackground.setOpacity(0);
            fadingBackground.setImage(null);
            fade = null;
        });
        fade = transition;
        transition.play();
    }

    /**
     * Cover-fit viewport that keeps the right-hand side of the artwork (where
     * the instrument stands) visible when the window is narrower than 3:2.
     */
    static Rectangle2D coverViewport(double imageWidth, double imageHeight,
                                     double viewWidth, double viewHeight) {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return null;
        }
        double scale = Math.max(viewWidth / imageWidth, viewHeight / imageHeight);
        double vw = Math.min(imageWidth, viewWidth / scale);
        double vh = Math.min(imageHeight, viewHeight / scale);
        double x = imageWidth - vw;            // anchor right
        double y = (imageHeight - vh) / 2.0;   // center vertically
        return new Rectangle2D(x, y, vw, vh);
    }

    private void updateViewports() {
        updateViewport(shownBackground);
        updateViewport(fadingBackground);
    }

    private void updateViewport(ImageView view) {
        Image image = view.getImage();
        if (image == null) return;
        Rectangle2D viewport = coverViewport(
                image.getWidth(), image.getHeight(),
                backgroundLayer.getWidth(), backgroundLayer.getHeight());
        view.setViewport(viewport);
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
                // When either selector has Tab focus it handles Left/Right itself.
                if (event.getTarget() == instrumentSelector || event.getTarget() == difficultySelector
                        || instrumentSelector.isFocused() || difficultySelector.isFocused()) {
                    return;
                }
                cycleInstrument(code == KeyCode.LEFT ? -1 : 1);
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
