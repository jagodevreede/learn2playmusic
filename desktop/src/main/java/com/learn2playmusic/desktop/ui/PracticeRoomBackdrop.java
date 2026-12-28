package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import java.net.URL;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Rectangle2D;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * The practice-room artwork layer shared by the main menu and exercise library:
 * instrument-specific cover-fit image, fading background crossfade, and the
 * difficulty lighting grade (tint gradient + ColorAdjust).
 */
final class PracticeRoomBackdrop extends StackPane {

    static final String BACKGROUND_DIR = "/com/learn2playmusic/desktop/backgrounds/";
    static final String FALLBACK_BACKGROUND = BACKGROUND_DIR + "base-loft-muse-scaled.jpg";

    private static final Duration CROSSFADE = Duration.millis(260);
    private static final List<String> TINT_STYLE_CLASSES =
            List.of("tint-easy", "tint-medium", "tint-hard");

    /** Brightness/saturation/contrast grade applied to the room image. */
    record DifficultyGrade(double brightness, double saturation, double contrast) { }

    private final Map<TransposingInstrument, Image> imageCache =
            new EnumMap<>(TransposingInstrument.class);
    private final ImageView shownBackground = new ImageView();
    private final ImageView fadingBackground = new ImageView();
    private final Pane backgroundLayer = new Pane(shownBackground, fadingBackground);
    private final ColorAdjust backgroundEffect = new ColorAdjust();
    private final Region shownTint = new Region();
    private final Region fadingTint = new Region();
    private final StackPane tintLayer = new StackPane(shownTint, fadingTint);

    private FadeTransition fade;
    private Timeline tintTimeline;
    private Difficulty tintFadingDifficulty;
    private TransposingInstrument instrument;

    PracticeRoomBackdrop() {
        setMouseTransparent(true);
        getStyleClass().add("practice-room-backdrop");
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
        getChildren().addAll(backgroundLayer, tintLayer);
    }

    /** Show an instrument and fade its room in. */
    void setInstrument(TransposingInstrument newInstrument) {
        if (newInstrument == null || newInstrument == instrument) return;
        instrument = newInstrument;
        showBackgroundFor(newInstrument);
    }

    /** Color-grade the room for a difficulty, crossfading tint and effect together. */
    void applyDifficulty(Difficulty difficulty, boolean animate) {
        Difficulty safe = difficulty == null ? Difficulty.EASY : difficulty;
        DifficultyGrade grade = gradeFor(safe);

        if (tintTimeline != null) {
            tintTimeline.stop();
            tintTimeline = null;
            if (tintFadingDifficulty != null) {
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

    static String tintStyleClass(Difficulty difficulty) {
        if (difficulty == null) return "tint-medium";
        return switch (difficulty) {
            case EASY -> "tint-easy";
            case MEDIUM -> "tint-medium";
            case HARD -> "tint-hard";
        };
    }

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
        URL url = PracticeRoomBackdrop.class.getResource(backgroundResource(inst));
        if (url == null) url = PracticeRoomBackdrop.class.getResource(FALLBACK_BACKGROUND);
        if (url == null) return null;
        Image image = new Image(url.toExternalForm(), false);
        if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) return null;
        imageCache.put(inst, image);
        return image;
    }

    private void showBackgroundFor(TransposingInstrument inst) {
        Image image = imageFor(inst);
        if (image == null) return;

        if (shownBackground.getImage() == null && fadingBackground.getOpacity() <= 0) {
            shownBackground.setImage(image);
            updateViewport(shownBackground);
            return;
        }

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
        double x = imageWidth - vw;
        double y = (imageHeight - vh) / 2.0;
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
}
