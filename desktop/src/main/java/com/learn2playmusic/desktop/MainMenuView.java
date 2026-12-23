package com.learn2playmusic.desktop;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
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
 * display and playable-range filter).
 *
 * <p>Keyboard: Up/Down selects a menu entry, Left/Right switches instrument,
 * Enter/Space activates the selected entry. Mouse hover selects entries too.
 */
public final class MainMenuView extends StackPane {

    static final String BACKGROUND_DIR = "/com/learn2playmusic/desktop/backgrounds/";
    static final String FALLBACK_BACKGROUND = BACKGROUND_DIR + "base-loft-muse-scaled.jpg";

    private static final Duration CROSSFADE = Duration.millis(260);

    private record Item(String label, Runnable action) { }

    private final Consumer<TransposingInstrument> onInstrumentChanged;
    private final List<Item> items = new ArrayList<>();
    private final List<Button> itemButtons = new ArrayList<>();
    private final Map<TransposingInstrument, Image> imageCache =
            new EnumMap<>(TransposingInstrument.class);

    private final ImageView shownBackground = new ImageView();
    private final ImageView fadingBackground = new ImageView();
    private final Pane backgroundLayer = new Pane(shownBackground, fadingBackground);
    private final Label instrumentLabel = new Label();
    private final Label instrumentCaption = new Label();
    private final Label statusLabel = new Label();

    private FadeTransition fade;
    private TransposingInstrument instrument;
    private int selectedIndex = 0;

    public MainMenuView(TransposingInstrument initialInstrument,
                        Consumer<TransposingInstrument> onInstrumentChanged,
                        Runnable onSelectExercise,
                        Runnable onLoadCustom,
                        Runnable onSettings,
                        Runnable onTuner,
                        Runnable onExit) {
        this.onInstrumentChanged = onInstrumentChanged != null
                ? onInstrumentChanged : chosen -> { };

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

        Region scrim = new Region();
        scrim.getStyleClass().add("main-menu-scrim");
        scrim.setMouseTransparent(true);

        VBox content = buildContent();
        StackPane.setAlignment(content, Pos.CENTER_LEFT);

        getChildren().addAll(backgroundLayer, scrim, content);
        select(0);
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);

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

        instrumentCaption.getStyleClass().add("menu-instrument-label");
        instrumentLabel.getStyleClass().add("menu-instrument-name");
        VBox instrumentText = new VBox(1, instrumentCaption, instrumentLabel);
        instrumentText.setAlignment(Pos.CENTER_LEFT);
        instrumentText.setMinWidth(272);
        instrumentText.setPrefWidth(272);

        Button prev = arrowButton("\u2039", "Previous instrument (Left arrow)", -1);
        Button next = arrowButton("\u203A", "Next instrument (Right arrow)", 1);

        HBox instrumentRow = new HBox(8, prev, instrumentText, next);
        instrumentRow.getStyleClass().add("menu-instrument");
        instrumentRow.setAlignment(Pos.CENTER_LEFT);
        instrumentRow.setMaxWidth(Region.USE_PREF_SIZE);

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

        Label hint = label("\u2191 \u2193  Navigate    \u2190 \u2192  Instrument    Enter  Select",
                "menu-hint");

        statusLabel.getStyleClass().add("menu-status");
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);

        VBox content = new VBox(kicker, title, subtitle,
                spacer(26), instrumentRow, spacer(18), menuItems, spacer(20), statusLabel,
                spacer(12), hint);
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

    private Button arrowButton(String glyph, String tooltip, int delta) {
        Button button = new Button(glyph);
        button.getStyleClass().add("menu-instrument-arrow");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(tooltip));
        button.setOnAction(e -> {
            cycleInstrument(delta);
            requestMenuFocus();
        });
        return button;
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
        updateInstrumentLabel();
        showBackgroundFor(newInstrument);
    }

    public TransposingInstrument getInstrument() {
        return instrument;
    }

    private void cycleInstrument(int delta) {
        TransposingInstrument next = nextInstrument(instrument, delta);
        if (next == instrument) return;
        setInstrument(next);
        onInstrumentChanged.accept(next);
    }

    private void updateInstrumentLabel() {
        instrumentCaption.setText("INSTRUMENT   "
                + (instrument.ordinal() + 1) + " / " + TransposingInstrument.values().length);
        instrumentLabel.setText(instrument.displayName());
    }

    /** Next/previous instrument in enum order, wrapping around both ends. */
    static TransposingInstrument nextInstrument(TransposingInstrument current, int delta) {
        TransposingInstrument[] values = TransposingInstrument.values();
        int index = current == null ? 0 : current.ordinal();
        int next = Math.floorMod(index + delta, values.length);
        return values[next];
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
            case LEFT -> {
                cycleInstrument(-1);
                event.consume();
            }
            case RIGHT -> {
                cycleInstrument(1);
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
