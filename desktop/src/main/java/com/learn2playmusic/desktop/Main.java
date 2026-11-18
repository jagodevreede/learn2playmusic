package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Rotate;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * BariPractice Live - JavaFX practice UI.
 *
 * <p>The layout follows the reference screenshot: a dark rounded panel with a
 * compact header, a white sheet-music page (intentionally NOT dark), a
 * slide-out settings panel, and a bottom score/streak/mic HUD.
 */
public class Main extends Application {

    private Stage stage;
    private Scene scene;
    private SheetMusicView sheetMusicView;
    private List<Note> expectedNotes = new ArrayList<>();
    private int divisions = 4;
    private double tempoBpm = 60.0;
    private boolean playing = false;
    private double lastViewportWidth = 0;
    private Metronome metronome;
    private ScheduledPlayback scheduledPlayback;
    private int barsBefore = 2;  // count-in bars (default 2)
    private FileChooser fileChooser;
    private MicInput micInput;
    private PitchProcessorListener pitchListener;

    // --- UI controls -------------------------------------------------------
    private Button loadBtn;
    private Button settingsBtn;
    private Button micStartBtn;
    private Button micStopBtn;
    private Button metroStartBtn;
    private Button metroStopBtn;
    private Button playBtn;
    private Button stopBtn;

    private ChoiceBox<String> tempoBox;
    private ChoiceBox<Metronome.Sound> soundBox;
    private ChoiceBox<String> countInBox;

    private Label titleLabel;
    private Label tempoLabel;
    private Label countInHeaderLabel;
    private Label statusLabel;
    private Label scoreLabel;
    private Label streakLabel;

    private VBox settingsPanel;
    private final LevelMeter levelMeter = new LevelMeter();

    private static final String AUTO_TEMPO = "Auto (from score)";

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        stage.setTitle("BariPractice Live");

        sheetMusicView = new SheetMusicView();

        fileChooser = new FileChooser();
        fileChooser.setTitle("Select MusicXML file");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("MusicXML Files", "*.mxl", "*.xml"));

        createControls();

        // ---------- Header -------------------------------------------------
        VBox headerLeft = new VBox(2, loadBtn, label("BariPractice Live", "accent-label"));
        VBox headerCenter = new VBox(2, titleLabel, tempoLabel);
        headerCenter.setAlignment(Pos.CENTER);
        VBox headerRight = new VBox(2, settingsBtn, countInHeaderLabel);
        headerRight.setAlignment(Pos.TOP_RIGHT);

        BorderPane header = new BorderPane();
        header.getStyleClass().add("header");
        header.setLeft(headerLeft);
        header.setCenter(headerCenter);
        header.setRight(headerRight);
        BorderPane.setAlignment(headerCenter, Pos.CENTER);
        BorderPane.setAlignment(headerRight, Pos.TOP_RIGHT);

        // ---------- White sheet-music page ---------------------------------
        StackPane page = new StackPane(sheetMusicView.getScrollPane());
        page.getStyleClass().add("page-frame");

        StackPane sheetStage = new StackPane(page);
        sheetStage.getStyleClass().add("sheet-stage");
        VBox.setVgrow(sheetStage, Priority.ALWAYS);

        // Settings floats over the top-right of the score, like the mockup.
        settingsPanel = createSettingsPanel();
        StackPane center = new StackPane(sheetStage, settingsPanel);
        StackPane.setAlignment(settingsPanel, Pos.TOP_RIGHT);
        StackPane.setMargin(settingsPanel, new Insets(10, 26, 0, 0));
        VBox.setVgrow(center, Priority.ALWAYS);

        // ---------- Footer HUD ---------------------------------------------
        HBox footer = createFooter();

        VBox panel = new VBox(0, header, center, footer);
        panel.getStyleClass().add("app-panel");

        StackPane root = new StackPane(panel);
        root.getStyleClass().add("root-pane");

        scene = new Scene(root, 1400, 900);
        scene.getStylesheets().add(
                getClass().getResource("/com/learn2playmusic/desktop/app.css").toExternalForm());
        stage.setScene(scene);

        // Zoom is set before show() so the first layout pass uses the right factor.
        sheetMusicView.setZoom(1.5);

        // Auto-size the engraved system to the viewport width.
        sheetMusicView.getScrollPane().viewportBoundsProperty().addListener(
                (obs, oldV, newV) -> updateSystemWidth());

        stage.show();

        // Verification helper: open the settings panel for screenshots.
        if (Boolean.getBoolean("demo.settings")) {
            toggleSettings();
        }

        // Auto-load a file supplied as a command-line argument (deferred so the
        // first layout pass has produced valid viewport bounds).
        if (getParameters().getRaw().size() > 0) {
            File file = new File(getParameters().getRaw().get(0));
            Platform.runLater(() -> {
                updateSystemWidth();
                loadFileFrom(file);
            });
        }
    }

    // ----------------------------------------------------------------------
    // UI construction
    // ----------------------------------------------------------------------

    private static Label label(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    private void createControls() {
        loadBtn = new Button("[ \uD83D\uDCC1 Load Score ]");
        loadBtn.getStyleClass().add("bracket-button");
        loadBtn.setOnAction(e -> loadFile());

        settingsBtn = bracketGearButton("Settings", e -> toggleSettings());

        titleLabel = label("No score loaded", "title-label");
        tempoLabel = label("\u266A = \u2013", "subtitle-label");
        countInHeaderLabel = label("Count-in: " + barsBefore + " bars", "hint-label");

        statusLabel = label("Ready \u2013 load a file", "hint-label");
        scoreLabel = label("SCORE: 0000 / 1000", "score-label");
        streakLabel = label("STREAK: 0\u00D7 (\u00D71.00) \uD83D\uDD25", "streak-label");

        tempoBox = new ChoiceBox<>();
        tempoBox.getItems().add(AUTO_TEMPO);
        tempoBox.getItems().addAll("60", "70", "80", "90", "100", "110", "120", "140", "160", "180", "200");
        tempoBox.setValue(AUTO_TEMPO);
        tempoBox.setOnAction(e -> {
            if (AUTO_TEMPO.equals(tempoBox.getValue())) {
                updateTempoLabel();  // back to the score's own tempo
                return;
            }
            try {
                tempoBpm = Double.parseDouble(tempoBox.getValue());
                updateTempoLabel();
                if (metronome != null) {
                    boolean wasRunning = metronome.isRunning();
                    if (wasRunning) stopMetronome();
                    metronome = new Metronome(tempoBpm, soundBox.getValue());
                    metronome.setBeatListener(this::onBeat);
                    if (wasRunning) startMetronome();
                }
            } catch (NumberFormatException ignored) {
                // ChoiceBox values are known-good numbers.
            }
        });

        soundBox = new ChoiceBox<>();
        soundBox.getItems().addAll(Metronome.Sound.values());
        soundBox.setValue(Metronome.Sound.CLICK);
        soundBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Metronome.Sound sound) {
                return sound == null ? "" : sound.name();
            }

            @Override
            public Metronome.Sound fromString(String string) {
                return Metronome.Sound.valueOf(string);
            }
        });

        countInBox = new ChoiceBox<>();
        countInBox.getItems().addAll("0 bars", "1 bar", "2 bars", "4 bars");
        countInBox.setValue("2 bars");
        countInBox.setOnAction(e -> {
            barsBefore = switch (countInBox.getValue()) {
                case "0 bars" -> 0;
                case "1 bar" -> 1;
                case "4 bars" -> 4;
                default -> 2;
            };
            countInHeaderLabel.setText("Count-in: " + barsBefore + " bars");
        });

        micStartBtn = new Button("[ Start Mic ]");
        micStartBtn.getStyleClass().add("bracket-button");
        micStartBtn.setDisable(true);
        micStartBtn.setOnAction(e -> startMic());

        micStopBtn = new Button("[ Stop Mic ]");
        micStopBtn.getStyleClass().add("bracket-button");
        micStopBtn.setDisable(true);
        micStopBtn.setOnAction(e -> stopMic());

        metroStartBtn = new Button("[ Start Metronome ]");
        metroStartBtn.getStyleClass().add("bracket-button");
        metroStartBtn.setDisable(true);
        metroStartBtn.setOnAction(e -> startMetronome());

        metroStopBtn = new Button("[ Stop Metronome ]");
        metroStopBtn.getStyleClass().add("bracket-button");
        metroStopBtn.setDisable(true);
        metroStopBtn.setOnAction(e -> stopMetronome());

        playBtn = new Button("\u25B6 Play Through ]");
        playBtn.getStyleClass().add("primary-button");
        playBtn.setDisable(true);
        playBtn.setOnAction(e -> startPlayThrough());

        stopBtn = new Button("[ \u25A0 Stop ]");
        stopBtn.getStyleClass().add("secondary-button");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopPlayThrough());
    }

    private VBox createSettingsPanel() {
        VBox panel = new VBox(6);
        panel.getStyleClass().add("settings-panel");
        panel.setPrefWidth(430);
        panel.setMaxWidth(430);
        panel.setMaxHeight(Region.USE_PREF_SIZE);
        panel.setVisible(false);
        panel.setManaged(false);

        Label open = styledBracketLabel("[ ");
        Label name = styledBracketLabel(" Settings ]");
        String headingStyle = "-fx-text-fill: #f2f3f4; -fx-font-size: 14px; -fx-font-weight: bold;";
        open.setStyle(headingStyle);
        name.setStyle(headingStyle);
        HBox heading = new HBox(3, open, gearGlyph(), name);
        heading.setAlignment(Pos.CENTER_LEFT);
        Button closeBtn = new Button("\u00D7");
        closeBtn.getStyleClass().add("bracket-button");
        closeBtn.setOnAction(e -> toggleSettings());
        HBox titleRow = new HBox(10, heading, closeBtn);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Region rule = new Region();
        rule.setPrefHeight(1);
        rule.setStyle("-fx-background-color: #3b3e41;");
        VBox.setMargin(rule, new Insets(2, 0, 4, 0));

        panel.getChildren().addAll(
                titleRow, rule,
                settingsRow("Tempo", tempoBox),
                settingsRow("Metronome", soundBox),
                settingsRow("Count-in", countInBox),
                settingsRow("Mic input", new HBox(6, micStartBtn, micStopBtn)),
                settingsRow("Click track", new HBox(6, metroStartBtn, metroStopBtn)),
                settingsRow("Sheet theme", row(
                        label("Light", "settings-label"),
                        todo("Dark theme"))),
                settingsRow("Pitch window", row(
                        label("\u00B150\u00A2", "settings-label"),
                        todo("Adjustable"))),
                settingsRow("Timing window", row(
                        label("\u00B130ms", "settings-label"),
                        todo("Adjustable"))),
                label("// TODO: audio tempo detection, live cents meter,\n"
                        + "//         streak multiplier, note colors", "hint-label"));

        return panel;
    }

    private static HBox settingsRow(String name, Node control) {
        Label l = label(name, "settings-label");
        l.setMinWidth(92);
        HBox row = new HBox(8, l, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static HBox row(Node... nodes) {
        HBox box = new HBox(8, nodes);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static Label todo(String text) {
        Label l = new Label("TODO: " + text);
        l.getStyleClass().add("todo-chip");
        l.setDisable(true);
        return l;
    }

    private HBox createFooter() {
        VBox transport = new VBox(5, new HBox(10, playBtn, stopBtn), statusLabel);
        VBox scoreBox = new VBox(3, scoreLabel, streakLabel);
        scoreBox.setAlignment(Pos.CENTER);
        HBox.setHgrow(scoreBox, Priority.ALWAYS);

        StackPane micIcon = new StackPane(micGlyph());
        micIcon.setPrefSize(14, 26);
        VBox meterBox = new VBox(3, levelMeter, label("\u221250c | 0 | +50c", "meter-scale"));
        meterBox.setAlignment(Pos.CENTER);

        StackPane battery = new StackPane();
        Rectangle shell = new Rectangle(26, 12);
        shell.setFill(Color.TRANSPARENT);
        shell.setStroke(Color.web("#6b7074"));
        shell.setStrokeWidth(1.5);
        Rectangle fill = new Rectangle(17, 7, Color.web("#2bbf73"));
        Rectangle nub = new Rectangle(2.5, 4, Color.web("#6b7074"));
        StackPane.setAlignment(nub, Pos.CENTER_RIGHT);
        StackPane.setMargin(nub, new Insets(0, -4, 0, 0));
        battery.getChildren().addAll(shell, fill, nub);
        // TODO: replace the decorative battery with real mic/audio status.
        battery.setAccessibleText("Microphone status (placeholder)");

        HBox right = new HBox(12, micIcon, meterBox, battery);
        right.setAlignment(Pos.CENTER_RIGHT);

        HBox footer = new HBox(18, transport, scoreBox, right);
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    /** Bracketed header button with a vector gear icon (no emoji font needed). */
    private static Button bracketGearButton(String text, EventHandler<ActionEvent> action) {
        HBox content = new HBox(3,
                styledBracketLabel("[ "), gearGlyph(), styledBracketLabel(" " + text + " ]"));
        content.setAlignment(Pos.CENTER_LEFT);
        Button button = new Button();
        button.setGraphic(content);
        button.getStyleClass().add("bracket-button");
        button.setOnAction(action);
        return button;
    }

    private static Label styledBracketLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("bracket-text");
        return l;
    }

    /** Simple 8-tooth gear drawn with shapes so it renders on every platform. */
    private static Group gearGlyph() {
        Color color = Color.web("#d9dbdd");
        Group gear = new Group();
        Circle ring = new Circle(6, 6, 3.8, Color.TRANSPARENT);
        ring.setStroke(color);
        ring.setStrokeWidth(1.4);
        gear.getChildren().add(ring);
        for (int i = 0; i < 8; i++) {
            Rectangle tooth = new Rectangle(5.1, 0.2, 1.8, 2.2);
            tooth.setFill(color);
            tooth.getTransforms().add(new Rotate(i * 45, 6, 6));
            gear.getChildren().add(tooth);
        }
        gear.getChildren().add(new Circle(6, 6, 1.4, color));
        return gear;
    }

    /** Small vector microphone glyph (more reliable than an emoji font). */
    private static Group micGlyph() {
        Color color = Color.web("#c9cccf");
        Rectangle capsule = new Rectangle(0, 0, 9, 15);
        capsule.setArcWidth(9);
        capsule.setArcHeight(9);
        capsule.setFill(color);

        Arc cradle = new Arc(4.5, 12, 7, 7, 0, 180);
        cradle.setFill(Color.TRANSPARENT);
        cradle.setStroke(color);
        cradle.setStrokeWidth(1.3);

        Line stem = new Line(4.5, 19, 4.5, 23);
        Line base = new Line(0.5, 23, 8.5, 23);
        stem.setStroke(color);
        stem.setStrokeWidth(1.3);
        base.setStroke(color);
        base.setStrokeWidth(1.3);

        return new Group(capsule, cradle, stem, base);
    }

    private void toggleSettings() {
        boolean show = !settingsPanel.isVisible();
        settingsPanel.setVisible(show);
        settingsPanel.setManaged(show);
        settingsPanel.setMouseTransparent(!show);
    }

    private void updateTempoLabel() {
        String source = AUTO_TEMPO.equals(tempoBox.getValue()) ? "Auto-Detected" : "Manual";
        tempoLabel.setText(String.format("\u266A = %.0f (%s)", tempoBpm, source));
        // TODO: tempo is read from the MusicXML file today; detect it from audio.
    }

    /** Recompute SheetView system width from the current viewport size. */
    private void updateSystemWidth() {
        ScrollPane scrollPane = sheetMusicView.getScrollPane();
        Bounds bounds = scrollPane.getViewportBounds();
        if (bounds == null || bounds.getWidth() <= 0) return;
        double zoomFactor = Math.max(sheetMusicView.getZoom(), 0.01);
        double w = Math.max(200, bounds.getWidth() - 4) / zoomFactor;
        if (Math.abs(w - lastViewportWidth) > 0.5) {
            lastViewportWidth = w;
            sheetMusicView.setSystemWidth(w);
            System.out.println("Auto-scaled system width to " + w);
        }
    }

    // ----------------------------------------------------------------------
    // Actions
    // ----------------------------------------------------------------------

    private void loadFile() {
        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile == null) return;
        loadFileFrom(selectedFile);
    }

    private void loadFileFrom(File selectedFile) {
        try {
            Path path = selectedFile.toPath();

            // 1) Render the sheet music (page color stays white).
            sheetMusicView.load(path);

            // 2) Parse our own model for scoring.
            Score score = MusicXmlParser.parse(selectedFile);
            this.expectedNotes.clear();
            this.expectedNotes.addAll(score.getNotes());
            this.divisions = score.getDivisions();
            this.tempoBpm = score.getTempoBpm();
            tempoBox.setValue(AUTO_TEMPO);
            updateTempoLabel();

            String title = score.getTitle();
            if (title == null || title.isBlank() || title.equalsIgnoreCase("Untitled")) {
                title = selectedFile.getName();
            }
            titleLabel.setText(title);

            // Prepare mic pitch detection for this score.
            micInput = new MicInput();
            pitchListener = new PitchProcessorListener(score);
            pitchListener.setUiCallback(new PitchProcessorListener.UiCallback() {
                @Override
                public void onScoreUpdate(double scoreValue, int streak, int maxStreak) {
                    Platform.runLater(() -> {
                        scoreLabel.setText(String.format("SCORE: %04.0f / 1000", scoreValue));
                        double multiplier = 1.0 + 0.05 * Math.max(0, streak - 3);
                        streakLabel.setText(String.format("STREAK: %d\u00D7 (\u00D7%.2f) \uD83D\uDD25",
                                streak, multiplier));
                        // TODO: apply the streak multiplier in the live scoring path
                        //       (ScoringEngine only uses it in evaluatePerformance).
                    });
                }
            });
            micInput.addListener(pitchListener);

            loadBtn.setDisable(false);
            micStartBtn.setDisable(false);
            metroStartBtn.setDisable(false);
            playBtn.setDisable(false);

            statusLabel.setText("Loaded " + expectedNotes.size() + " notes, " + tempoBpm + " bpm");
        } catch (Exception ex) {
            ex.printStackTrace();
            statusLabel.setText("Error loading file: " + ex.getMessage());
        }

        // Auto-screenshot for headless verification.
        if (Boolean.getBoolean("demo.screenshot")) {
            takeSnapshot("/private/var/folders/rj/ft2p1x0973zb2dt2d757mchm0000gn/T/opencode/scene.png");
        }
    }

    private void startMic() {
        if (micInput == null || micInput.isRunning()) return;
        micInput.start();
        micStartBtn.setDisable(true);
        micStopBtn.setDisable(false);
        statusLabel.setText("Mic started \u2013 play along!");
    }

    private void stopMic() {
        if (micInput == null || !micInput.isRunning()) return;
        micInput.stop();
        micStartBtn.setDisable(false);
        micStopBtn.setDisable(true);
        statusLabel.setText("Mic stopped");
    }

    private void startMetronome() {
        if (metronome != null) return;
        metronome = new Metronome(tempoBpm, soundBox.getValue());
        metronome.setBeatListener(this::onBeat);
        metronome.start();
        metroStartBtn.setDisable(true);
        metroStopBtn.setDisable(false);
        statusLabel.setText("Metronome started at " + tempoBpm + " bpm (" + soundBox.getValue() + ")");
    }

    private void stopMetronome() {
        if (metronome == null) return;
        metronome.stop();
        metronome = null;
        metroStartBtn.setDisable(false);
        metroStopBtn.setDisable(true);
        statusLabel.setText("Metronome stopped");
    }

    /** Called on every metronome beat; steps through notes when Play Through is active. */
    private void onBeat(int beatNumber) {
        Platform.runLater(() -> {
            if (playing && scheduledPlayback != null) {
                scheduledPlayback.onBeat(beatNumber);
            }
        });
    }

    private void startPlayThrough() {
        if (metronome == null || !metronome.isRunning()) {
            statusLabel.setText("Start the metronome first");
            return;
        }
        if (playing) return;

        playing = true;
        scheduledPlayback = new ScheduledPlayback(expectedNotes, divisions, tempoBpm, sheetMusicView, barsBefore);
        scheduledPlayback.start();

        // Kick drum for the count-in lead-in (kept audible even when NONE is chosen).
        metronome.setSound(Metronome.Sound.KICK);

        playBtn.setDisable(true);
        stopBtn.setDisable(false);
        metroStartBtn.setDisable(true);
        metroStopBtn.setDisable(true);
        micStartBtn.setDisable(true);
        micStopBtn.setDisable(true);

        statusLabel.setText("Play-through active \u2013 count-in " + barsBefore + " bars");
    }

    private void stopPlayThrough() {
        if (!playing) return;
        playing = false;
        if (scheduledPlayback != null) {
            scheduledPlayback.stop();
            scheduledPlayback = null;
        }

        playBtn.setDisable(false);
        stopBtn.setDisable(true);
        metroStartBtn.setDisable(false);
        metroStopBtn.setDisable(false);
        micStartBtn.setDisable(false);
        micStopBtn.setDisable(false);

        sheetMusicView.clearAllHighlights();
        sheetMusicView.setCursorQuarters(0);
        statusLabel.setText("Play-through stopped");
    }

    /** Renders the current scene to a PNG file (used for headless verification). */
    private void takeSnapshot(String path) {
        try {
            Node root = scene.getRoot();
            javafx.scene.image.WritableImage img = new javafx.scene.image.WritableImage(
                    (int) Math.ceil(root.getBoundsInLocal().getWidth()),
                    (int) Math.ceil(root.getBoundsInLocal().getHeight()));
            root.snapshot(null, img);
            java.io.File f = new java.io.File(path);
            javax.imageio.ImageIO.write(
                    javafx.embed.swing.SwingFXUtils.fromFXImage(img, null), "png", f);
            System.out.println("Snapshot saved to " + path);
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /**
     * Decorative microphone level meter in the HUD.
     * TODO: feed it from MicInput's RMS / pitch confidence and the pitch
     * deviation in cents so the bars and scale reflect the live performance.
     */
    private static final class LevelMeter extends HBox {
        private final Rectangle[] bars;
        private static final int[] HEIGHTS = {7, 11, 15, 19, 14, 10, 7, 5, 3};

        LevelMeter() {
            super(3);
            bars = new Rectangle[HEIGHTS.length];
            for (int i = 0; i < HEIGHTS.length; i++) {
                StackPane slot = new StackPane();
                slot.setPrefSize(3, 20);
                Rectangle bar = new Rectangle(3, HEIGHTS[i], Color.web("#2bbf73"));
                StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
                bars[i] = bar;
                slot.getChildren().add(bar);
                getChildren().add(slot);
            }
            setAlignment(Pos.CENTER_LEFT);
        }

        void setLevel(double level01) {
            int lit = (int) Math.round(Math.max(0, Math.min(1, level01)) * bars.length);
            for (int i = 0; i < bars.length; i++) {
                bars[i].setFill(Color.web(i < lit ? "#2bbf73" : "#414548"));
            }
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
