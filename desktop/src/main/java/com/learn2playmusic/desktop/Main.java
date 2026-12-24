package com.learn2playmusic.desktop;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseCatalog;
import com.learn2playmusic.core.exercise.ExerciseNote;
import com.learn2playmusic.core.exercise.PrimaVistaGenerator;
import com.learn2playmusic.core.exercise.PrimaVistaLevel;
import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreTracker;
import com.sheetmusic4j.core.model.Chord;
import com.sheetmusic4j.core.model.MusicElement;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Learn2Play Music - JavaFX practice UI.
 *
 * <p>The layout follows the reference screenshot: a dark rounded panel with a
 * compact header, a white sheet-music page (intentionally NOT dark), a
 * full-screen settings menu, and a bottom score/streak/mic HUD.
 */
public class Main extends Application {

    private enum Screen { MENU, EXERCISES, PRIMA_VISTA, STARTUP, PRACTICE, TUNER, SETTINGS }

    /** ARMED means the run is waiting for the player's first note. */
    private enum RunState { IDLE, ARMED, RUNNING }

    private Stage stage;
    private Scene scene;
    private SheetMusicView sheetMusicView;
    private SessionSettings settings;
    private CliOptions cli;
    private java.nio.file.Path settingsPath;
    private StartupView startupView;
    private MainMenuView mainMenuView;
    private ExerciseMenuView exerciseMenuView;
    private PrimaVistaMenuView primaVistaMenuView;
    private SettingsMenuView settingsMenuView;
    /** Generated exercise currently loaded into the scorer, or null for custom files. */
    private String loadedExerciseId;
    /** Full 16-measure Prima Vista exercise when one is loaded, for two-bar chunk viewing. */
    private Exercise loadedPrimaVistaExercise;
    /** Zero-based measure index at which the current Prima Vista view chunk starts. */
    private int primaVistaViewStartMeasure = 0;
    private boolean progressDirty;
    private BorderPane header;
    private Button setupBtn;
    private Screen currentScreen = Screen.MENU;
    /** Where the tuner returns to when its back button is pressed. */
    private Screen tunerReturnScreen = Screen.MENU;
    /** Where the settings menu returns to when its back button is pressed. */
    private Screen settingsReturnScreen = Screen.MENU;
    private SessionSettings.Mode activeMode = SessionSettings.Mode.GUIDED;
    private List<Note> expectedNotes = new ArrayList<>();
    /** Engraved elements corresponding to expectedNotes, for score feedback. */
    private List<MusicElement> noteElements = new ArrayList<>();
    private int divisions = 4;
    /** Written-to-sounding semitone offset from the score (baritone sax = -21). */
    private double transposeSemitones = 0.0;
    private double scoreTempoBpm = 60.0;
    private double tempoBpm = 60.0;
    /** Single timing reference shared by the metronome, play-through and scorer. */
    private final PlaybackClock clock = new PlaybackClock();
    private RunState runState = RunState.IDLE;
    private double lastViewportWidth = 0;
    private Metronome metronome;
    private ScheduledPlayback scheduledPlayback;
    private int barsBefore = 2;  // count-in bars (default 2)
    /** Keep a little audio before the trigger so the first note's attack survives the trim. */
    private static final long FIRST_NOTE_PRE_ROLL_NS = 40_000_000L;
    private FileChooser fileChooser;
    private MicInput micInput;
    private TakeRecorder takeRecorder;
    private PitchProcessorListener pitchListener;
    private String loadedTitle = "No score loaded";
    private boolean tunerActive = false;

    // --- UI controls -------------------------------------------------------
    private Button backBtn;
    private Button settingsBtn;
    private Button tunerToggleBtn;
    private Button tunerReturnBtn;
    private TunerView tunerView;
    private StackPane practiceCenter;
    private HBox practiceFooter;
    private HBox tunerFooter;
    private Button recordToggleBtn;
    private Button playBtn;
    private Button stopBtn;
    private Label recIndicator;

    private Label headerKickerLabel;
    private Label titleLabel;
    private Label tempoLabel;
    private Label countInHeaderLabel;
    private Label statusLabel;
    private Label scoreLabel;
    private Label streakLabel;

    private final LevelMeter levelMeter = new LevelMeter();

    private static final PseudoClass RECORDING = PseudoClass.getPseudoClass("recording");

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        stage.setTitle("Learn2Play Music");

        // ---------- Settings & CLI ------------------------------------------
        cli = CliOptions.parse(getParameters().getRaw().toArray(String[]::new));
        if (cli.help) {
            System.out.println(cli.usage());
            Platform.exit();
            return;
        }
        if (cli.hasErrors()) {
            System.err.println(String.join("\n", cli.errors));
            System.err.println(cli.usage());
            Platform.exit();
            return;
        }
        settingsPath = cli.settingsFile != null
                ? cli.settingsFile : SessionSettings.defaultPath();
        if (cli.resetSettings) {
            try {
                Files.deleteIfExists(settingsPath);
            } catch (IOException ex) {
                System.err.println("Could not reset settings: " + ex.getMessage());
            }
            settings = SessionSettings.defaults();
        } else {
            settings = SessionSettings.load(settingsPath);
        }
        try {
            cli.applyTo(settings);  // one-off overrides, never persisted
        } catch (IllegalArgumentException ex) {
            System.err.println(ex.getMessage());
            System.err.println(cli.usage());
            Platform.exit();
            return;
        }
        resolveSelectedExerciseAtLaunch();
        if (Boolean.getBoolean("demo.tuner")) {
            settings.setMode(SessionSettings.Mode.TUNER);
        }

        sheetMusicView = new SheetMusicView();

        // One shared mic feed: the practice scorer and the tuner both listen to it.
        micInput = new MicInput();
        micInput.setSelectedInstrument(settings.getTunerInstrument());
        // The tuner slider drives the macOS system input volume, which is
        // where clipping happens. The software gain is pinned to 0 dB
        // unless --mic-gain was passed explicitly for this launch: values
        // saved by the old in-app slider (e.g. -21 dB) must not silently
        // attenuate on top of the system volume and starve pitch detection.
        micInput.setGainDb(settings.hasCliOverride(SessionSettings.KEY_MIC_GAIN)
                ? settings.getMicGainDb() : 0.0);
        tunerView = new TunerView(settings.getTunerInstrument(), this::onTunerInstrumentChanged,
                settings.getReferencePitchHz());
        micInput.addListener(tunerView);
        micInput.addLevelListener(tunerView);

        fileChooser = new FileChooser();
        fileChooser.setTitle("Select MusicXML file");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("MusicXML Files", "*.mxl", "*.xml"));

        createControls();
        startupView = new StartupView(settings, fileChooser,
                this::saveSettings, this::startSession,
                this::openTunerFromSetup, this::resetSettings, this::showMainMenu,
                this::openExerciseLibrary);
        mainMenuView = new MainMenuView(settings.getTunerInstrument(), settings.getDifficulty(),
                this::onTunerInstrumentChanged, this::onMenuDifficultyChanged,
                this::openExerciseLibrary, this::openPrimaVista, this::loadCustomFromMenu,
                this::openMenuSettings, this::openTunerFromMenu, this::exitApp);
        exerciseMenuView = new ExerciseMenuView(
                this::selectExercise, this::showMainMenu,
                this::onMenuDifficultyChanged,
                settings::getExerciseProgressPercent);
        primaVistaMenuView = new PrimaVistaMenuView(settings,
                this::selectPrimaVista, this::showMainMenu,
                settings::getExerciseProgressPercent, this::saveSettings);
        settingsMenuView = new SettingsMenuView(settings, createSettingsMenuListener());

        // ---------- Header -------------------------------------------------
        VBox headerLeft = new VBox(backBtn);
        headerLeft.setAlignment(Pos.CENTER_LEFT);
        VBox headerCenter = new VBox(1, headerKickerLabel, titleLabel, tempoLabel);
        headerCenter.setAlignment(Pos.CENTER);
        HBox headerButtons = new HBox(8, setupBtn, settingsBtn);
        headerButtons.setAlignment(Pos.CENTER_RIGHT);
        VBox headerRight = new VBox(3, headerButtons, countInHeaderLabel);
        headerRight.setAlignment(Pos.TOP_RIGHT);

        header = new BorderPane();
        header.getStyleClass().add("header");
        header.setLeft(headerLeft);
        header.setCenter(headerCenter);
        header.setRight(headerRight);
        BorderPane.setAlignment(headerLeft, Pos.CENTER_LEFT);
        BorderPane.setAlignment(headerCenter, Pos.CENTER);
        BorderPane.setAlignment(headerRight, Pos.TOP_RIGHT);

        // ---------- White sheet-music page -----------------------------------
        StackPane page = new StackPane(sheetMusicView.getScrollPane());
        page.getStyleClass().add("page-frame");

        StackPane sheetStage = new StackPane(page);
        sheetStage.getStyleClass().add("sheet-stage");

        practiceCenter = new StackPane(sheetStage);
        practiceCenter.getStyleClass().add("practice-screen");
        VBox.setVgrow(practiceCenter, Priority.ALWAYS);

        // ---------- Footer HUD ---------------------------------------------
        practiceFooter = createFooter();
        tunerFooter = createTunerFooter();

        // Screen switcher: menu, exercise library, setup, practice, tuner and settings share the window.
        StackPane screens = new StackPane(practiceCenter, tunerView, startupView,
                exerciseMenuView, primaVistaMenuView, mainMenuView, settingsMenuView);
        VBox.setVgrow(screens, Priority.ALWAYS);
        StackPane footers = new StackPane(practiceFooter, tunerFooter);
        setNodeVisible(tunerView, false);
        setNodeVisible(tunerFooter, false);
        setNodeVisible(settingsMenuView, false);
        setNodeVisible(primaVistaMenuView, false);

        VBox panel = new VBox(0, header, screens, footers);
        panel.getStyleClass().add("app-panel");

        StackPane root = new StackPane(panel);
        root.getStyleClass().add("root-pane");

        scene = new Scene(root, 1400, 900);
        scene.getStylesheets().add(
                getClass().getResource("/com/learn2playmusic/desktop/app.css").toExternalForm());
        stage.setScene(scene);

        // Zoom is set before show() so the first layout pass uses the right factor.
        sheetMusicView.setZoom(settings.getZoomPercent() / 100.0);

        // Auto-size the engraved system to the viewport width.
        sheetMusicView.getScrollPane().viewportBoundsProperty().addListener(
                (obs, oldV, newV) -> updateSystemWidth());

        stage.show();
        stage.setOnCloseRequest(e -> shutdownRecording());
        syncPanelFromSettings();

        // Verification helpers / explicit --autostart skip the setup screen.
        boolean autoStart = cli.autoStart
                || Boolean.getBoolean("demo.settings")
                || Boolean.getBoolean("demo.tuner")
                || Boolean.getBoolean("demo.screenshot")
                || Boolean.getBoolean("demo.notes");

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.ESCAPE || event.isConsumed()) return;
            if (tunerActive) {
                returnFromTuner();
                event.consume();
            } else if (currentScreen == Screen.PRACTICE) {
                goBackFromPractice();
                event.consume();
            } else if (currentScreen == Screen.SETTINGS) {
                returnFromSettings();
                event.consume();
            }
        });

        showScreen(Screen.MENU);

        if (Boolean.getBoolean("demo.startup")) {
            Platform.runLater(() -> takeSnapshot(snapshotPath("startup.png").toString()));
        }
        if (Boolean.getBoolean("demo.exercises")) {
            Platform.runLater(() -> {
                showScreen(Screen.EXERCISES);
                javafx.animation.PauseTransition pause =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(600));
                pause.setOnFinished(e -> takeSnapshot(snapshotPath("exercises.png").toString()));
                pause.play();
            });
        }
        if (Boolean.getBoolean("demo.primaVista")) {
            Platform.runLater(() -> {
                showScreen(Screen.PRIMA_VISTA);
                javafx.animation.PauseTransition pause =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(600));
                pause.setOnFinished(e -> takeSnapshot(snapshotPath("prima-vista.png").toString()));
                pause.play();
            });
        }

        if (autoStart) {
            Platform.runLater(() -> {
                updateSystemWidth();
                startSession();
                if (Boolean.getBoolean("demo.tuner")) tunerView.showDemoValues();
                if (Boolean.getBoolean("demo.settings") && currentScreen != Screen.STARTUP) {
                    showScreen(Screen.SETTINGS);
                }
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

    private static void setNodeVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private void createControls() {
        backBtn = new Button("\u2039  Main menu");
        backBtn.getStyleClass().add("glass-button");
        backBtn.setOnAction(e -> handleBack());

        settingsBtn = glassGearButton("Settings", e -> openSettingsFromPractice());

        setupBtn = new Button("Setup");
        setupBtn.getStyleClass().add("glass-button");
        setupBtn.setOnAction(e -> showScreen(Screen.STARTUP));

        // Tuning-fork icon buttons replace the old text button in the header.
        tunerToggleBtn = new Button();
        tunerToggleBtn.getStyleClass().add("tuner-toggle-button");
        tunerToggleBtn.setOnAction(e -> switchScreen());

        tunerReturnBtn = new Button();
        tunerReturnBtn.getStyleClass().add("tuner-toggle-button");
        tunerReturnBtn.setOnAction(e -> returnFromTuner());

        tunerToggleBtn.setGraphic(tuningForkGlyph());
        tunerReturnBtn.setGraphic(tuningForkGlyph());

        headerKickerLabel = label("PRACTICE STUDIO", "header-kicker");
        titleLabel = label(loadedTitle, "title-label");
        tempoLabel = label("\u266A = \u2013", "subtitle-label");
        countInHeaderLabel = label("Count-in: " + barsBefore + " bars", "header-meta");

        statusLabel = label("Ready \u2013 load a file", "footer-status");
        scoreLabel = label("SCORE: 0000 / 1000", "score-label");
        streakLabel = label("STREAK: 0\u00D7 (\u00D71.00) \uD83D\uDD25", "streak-label");

        playBtn = new Button("[ \u25B6 Play Through ]");
        playBtn.getStyleClass().add("primary-button");
        playBtn.setDisable(true);
        playBtn.setOnAction(e -> {
            if (isLoadedPrimaVista() && runState == RunState.IDLE) {
                startPrimaVistaReplay();
            } else if (activeMode == SessionSettings.Mode.FIRST_NOTE) {
                armFirstNoteRun();
            } else {
                startPlayThrough();
            }
        });

        stopBtn = new Button("[ \u25A0 Stop ]");
        stopBtn.getStyleClass().add("secondary-button");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopPlayThrough());

        recIndicator = label("\u25CF REC", "rec-indicator");
        recIndicator.setVisible(false);
        recIndicator.setManaged(false);
    }

    private SettingsMenuView.Listener createSettingsMenuListener() {
        return new SettingsMenuView.Listener() {
            @Override
            public void onBack() {
                returnFromSettings();
            }

            @Override
            public void onTempoChanged(String tempoValue) {
                settings.applyValue(SessionSettings.KEY_TEMPO, tempoValue);
                settings.clearCliOverride(SessionSettings.KEY_TEMPO);
                updateEffectiveTempo();
                // A running metronome must restart so beat 1 and the shared clock
                // move to the new tempo.
                if (metronome != null && metronome.isRunning() && runState == RunState.IDLE) {
                    stopMetronome();
                    startMetronome();
                }
                saveSettings();
            }

            @Override
            public void onMetronomeSoundChanged(Metronome.Sound sound) {
                settings.applyValue(SessionSettings.KEY_METRO_SOUND, sound.name());
                settings.clearCliOverride(SessionSettings.KEY_METRO_SOUND);
                saveSettings();
            }

            @Override
            public void onCountInChanged(int bars) {
                settings.applyValue(SessionSettings.KEY_COUNT_IN, Integer.toString(bars));
                settings.clearCliOverride(SessionSettings.KEY_COUNT_IN);
                barsBefore = settings.getCountInBars();
                updateCountInHeader();
                saveSettings();
            }

            @Override
            public void onRecordChanged(boolean record) {
                settings.applyValue(SessionSettings.KEY_RECORD, Boolean.toString(record));
                settings.clearCliOverride(SessionSettings.KEY_RECORD);
                saveSettings();
                if (startupView != null) startupView.refresh();
            }

            @Override
            public void onMetronomeStart() {
                startMetronome();
            }

            @Override
            public void onMetronomeStop() {
                stopMetronome();
            }
        };
    }

    private HBox createFooter() {
        VBox transport = new VBox(5, new HBox(10, playBtn, stopBtn, recIndicator), statusLabel);
        VBox scoreBox = new VBox(3, scoreLabel, streakLabel);
        scoreBox.getStyleClass().add("hud-card");
        scoreBox.setAlignment(Pos.CENTER);
        scoreBox.setMaxWidth(Region.USE_PREF_SIZE);
        scoreBox.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane scoreArea = new StackPane(scoreBox);
        HBox.setHgrow(scoreArea, Priority.ALWAYS);

        // Clickable record button: red dot while a take is active, grey otherwise.
        recordToggleBtn = new Button();
        recordToggleBtn.getStyleClass().add("record-toggle-button");
        recordToggleBtn.setOnAction(e -> toggleRecording());
        updateRecordIcon();

        VBox meterBox = new VBox(3, levelMeter, label("\u221250c | 0 | +50c", "meter-scale"));
        meterBox.setAlignment(Pos.CENTER);

        HBox right = new HBox(12, tunerToggleBtn, recordToggleBtn, meterBox);
        right.setAlignment(Pos.CENTER_RIGHT);

        HBox footer = new HBox(18, transport, scoreArea, right);
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    private HBox createTunerFooter() {
        HBox micButtons = new HBox(10, tunerReturnBtn);
        Label hint = label("CLOSEST NOTE  \u00B7  CENTS DEVIATION  \u00B7  \u25CF GREEN = IN TUNE",
                "footer-status");
        hint.setAlignment(Pos.CENTER);
        HBox.setHgrow(hint, Priority.ALWAYS);

        HBox footer = new HBox(18, micButtons, hint);
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    /** Glass header button with a vector gear icon (no emoji font needed). */
    private static Button glassGearButton(String text, EventHandler<ActionEvent> action) {
        Button button = new Button(text, gearGlyph());
        button.setGraphicTextGap(7);
        button.getStyleClass().add("glass-button");
        button.setOnAction(action);
        return button;
    }

    /** Simple 8-tooth gear drawn with shapes so it renders on every platform. */
    private static Group gearGlyph() {
        Color color = Color.web("#f0e3cc");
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

    /** Static vector tuning-fork glyph used to open/close the tuner screen. */
    private static Group tuningForkGlyph() {
        Color color = Color.web("#f0e3cc");
        double prong = 2.6;

        Rectangle left = new Rectangle(0, 0, prong, 15.0);
        left.setArcWidth(prong);
        left.setArcHeight(prong);
        left.setFill(color);
        Rectangle right = new Rectangle(7.4, 0, prong, 15.0);
        right.setArcWidth(prong);
        right.setArcHeight(prong);
        right.setFill(color);

        Arc bowl = new Arc(5, 15.0, 5, 5, 0, 180);
        bowl.setFill(Color.TRANSPARENT);
        bowl.setStroke(color);
        bowl.setStrokeWidth(prong);

        Line stem = new Line(5, 20.0, 5, 25.0);
        stem.setStroke(color);
        stem.setStrokeWidth(prong);
        Circle knob = new Circle(5, 26.5, 2.6, color);

        Group glyph = new Group(left, right, bowl, stem, knob);
        glyph.setRotate(45);  // prongs up-right, stem down-left
        return glyph;
    }

    /** Vector record dot: red while a take is being captured, grey otherwise. */
    private static Group recordGlyph(boolean recording) {
        Color color = Color.web(recording ? "#ef6b6b" : "#8c7d6b");
        return new Group(new Circle(7, 7, 5.5, color));
    }

    /** True while the loaded score is a generated exercise, not a custom file. */
    private boolean isGeneratedExerciseSelected() {
        return settings != null && settings.getExerciseId() != null
                && !settings.hasCliOverride(SessionSettings.KEY_SCORE);
    }

    /** Update the top-left back button label and tooltip for the current screen. */
    private void updateBackButton() {
        if (backBtn == null) return;
        if (tunerActive) {
            backBtn.setText("\u2039  Back");
            setTooltipText(backBtn, "Return to the previous screen (Esc)");
            return;
        }
        if (isLoadedPrimaVista()) {
            backBtn.setText("\u2039  Prima Vista");
            setTooltipText(backBtn, "Back to the Prima Vista screen (Esc)");
            return;
        }
        boolean exercises = isGeneratedExerciseSelected();
        backBtn.setText(exercises ? "\u2039  Exercises" : "\u2039  Main menu");
        setTooltipText(backBtn, exercises
                ? "Back to the exercise library (Esc)"
                : "Back to the main menu (Esc)");
    }

    /** Header back button: leave the tuner or the practice screen. */
    private void handleBack() {
        if (tunerActive) {
            returnFromTuner();
        } else if (currentScreen == Screen.PRACTICE) {
            goBackFromPractice();
        }
    }

    /** Return from the play screen to the library, Prima Vista screen or main menu. */
    private void goBackFromPractice() {
        if (isLoadedPrimaVista()) showScreen(Screen.PRIMA_VISTA);
        else if (isGeneratedExerciseSelected()) showScreen(Screen.EXERCISES);
        else showScreen(Screen.MENU);
    }

    /** True while a take is being written, however it was started. */
    private boolean isRecording() {
        return (takeRecorder != null && takeRecorder.isRecording())
                || (micInput != null && micInput.isRecording());
    }

    /** Refresh the HUD record button dot, tooltip and the REC label together. */
    private void updateRecordingUi() {
        boolean recording = isRecording();
        if (recIndicator != null) {
            recIndicator.setVisible(recording);
            recIndicator.setManaged(recording);
        }
        updateRecordIcon();
    }

    /** Refresh the HUD record button graphic and tooltip from the take state. */
    private void updateRecordIcon() {
        if (recordToggleBtn == null) return;
        boolean recording = isRecording();
        recordToggleBtn.setGraphic(recordGlyph(recording));
        recordToggleBtn.pseudoClassStateChanged(RECORDING, recording);
        setTooltipText(recordToggleBtn, recording
                ? "Recording \u2013 click to stop" : "Not recording \u2013 click to record");
        recordToggleBtn.setAccessibleText(
                "Recording: " + (recording ? "on" : "off") + " (click to toggle)");
    }

    /** Update a control's tooltip text without replacing the Tooltip instance. */
    private static void setTooltipText(Control control, String text) {
        if (text == null) {
            control.setTooltip(null);
            return;
        }
        Tooltip tooltip = control.getTooltip();
        if (tooltip == null) {
            control.setTooltip(new Tooltip(text));
        } else {
            tooltip.setText(text);
        }
    }

    /** Toggle a manual recording take from the HUD record button. */
    private void toggleRecording() {
        if (isRecording()) {
            stopManualRecording();
        } else {
            startManualRecording();
        }
    }

    /** Start a take on demand (the mic is started automatically if needed). */
    private void startManualRecording() {
        if (isRecording()) return;
        if (micInput == null || !micInput.isRunning()) {
            startMic();
            if (micInput == null || !micInput.isRunning()) return;
        }
        if (takeRecorder == null) {
            Path recordingDir = prepareRecording();
            if (recordingDir == null) {
                statusLabel.setText("Recording is not available in this session");
                return;
            }
            try {
                takeRecorder = new TakeRecorder(micInput, recordingDir, loadedTitle);
            } catch (IOException ex) {
                statusLabel.setText("Could not prepare recordings: " + ex.getMessage());
                return;
            }
        }
        try {
            String takeName = takeRecorder.startTake();
            updateRecordingUi();
            statusLabel.setText("Recording " + takeName + " \u2013 play along!");
        } catch (IOException | RuntimeException ex) {
            updateRecordingUi();
            statusLabel.setText("Could not start recording: " + ex.getMessage());
        }
    }

    /** Stop a take started from the HUD record button (armed runs discard it). */
    private void stopManualRecording() {
        if (takeRecorder == null || !takeRecorder.isRecording()) {
            updateRecordingUi();
            return;
        }
        if (runState == RunState.ARMED) {
            takeRecorder.cancelTake();
            updateRecordingUi();
            statusLabel.setText("Recording cancelled");
            return;
        }
        Path take = stopRecordingTake();
        updateRecordingUi();
        statusLabel.setText(take != null ? "Take saved to " + take : "Recording stopped");
    }

    /** Return from the exercise/session screen to the main menu. */
    private void showMainMenu() {
        showScreen(Screen.MENU);
    }

    /** Main menu: Select exercise opens the generated-exercise library. */
    private void openExerciseLibrary() {
        showScreen(Screen.EXERCISES);
    }

    /** Main menu: Prima Vista opens the sight-reading range/register picker. */
    private void openPrimaVista() {
        showScreen(Screen.PRIMA_VISTA);
    }

    /** Exercise library: materialise the level and go straight into the play screen. */
    private void selectExercise(Exercise exercise) {
        try {
            loadedPrimaVistaExercise = null;
            Path file = ExerciseStore.write(exercise, settings.getTunerInstrument());
            settings.selectExercise(exercise.id(), file.toString());
            // Tuner-only is not an exercise session mode; picking a level starts practice.
            if (settings.getMode() == SessionSettings.Mode.TUNER) {
                settings.setMode(SessionSettings.Mode.GUIDED);
            }
            saveSettings();
            startSession();
        } catch (IOException ex) {
            System.err.println("Could not generate exercise: " + ex.getMessage());
        }
    }

    /** Exercise library: start a fresh random Prima Vista run, always first-note armed and Easy. */
    private void selectPrimaVista(PrimaVistaLevel level) {
        if (level == null) return;
        settings.selectExercise(level.id(), "");
        settings.setMode(SessionSettings.Mode.FIRST_NOTE);
        settings.applyValue(SessionSettings.KEY_DIFFICULTY, Difficulty.EASY.name());
        startSession();
    }

    private static boolean isPrimaVistaId(String id) {
        return PrimaVistaLevel.isPrimaVistaId(id);
    }

    private boolean isLoadedPrimaVista() {
        return loadedPrimaVistaExercise != null && loadedExerciseId != null
                && loadedExerciseId.equals(loadedPrimaVistaExercise.id())
                && isPrimaVistaId(loadedExerciseId);
    }

    private boolean isPrimaVistaSelected() {
        return settings != null
                && !settings.hasCliOverride(SessionSettings.KEY_SCORE)
                && PrimaVistaLevel.fromId(settings.getExerciseId()).isPresent();
    }

    /**
     * Generate a fresh random Prima Vista round for the currently selected
     * level/range/instrument, write its full 16-measure file and update settings.
     */
    private boolean prepareFreshPrimaVistaExercise() {
        java.util.Optional<PrimaVistaLevel> levelOpt =
                PrimaVistaLevel.fromId(settings.getExerciseId());
        if (levelOpt.isEmpty()) return false;
        PrimaVistaLevel level = levelOpt.get();
        PrimaVistaRange range = settings.getPrimaVistaRange(settings.getTunerInstrument());
        Exercise exercise = PrimaVistaGenerator.generate(level, range, new java.util.Random());
        try {
            Path file = ExerciseStore.write(exercise, settings.getTunerInstrument());
            settings.selectExercise(level.id(), file.toString());
            loadedPrimaVistaExercise = exercise;
            return true;
        } catch (IOException ex) {
            System.err.println("Could not generate Prima Vista exercise: " + ex.getMessage());
            return false;
        }
    }

    /** Play button in Prima Vista: every run gets a new random 16 measures. */
    private void startPrimaVistaReplay() {
        if (runState != RunState.IDLE || !isPrimaVistaSelected()) return;
        activeMode = SessionSettings.Mode.FIRST_NOTE;
        settings.setMode(SessionSettings.Mode.FIRST_NOTE);
        settings.applyValue(SessionSettings.KEY_DIFFICULTY, Difficulty.EASY.name());
        if (!prepareFreshPrimaVistaExercise()) {
            statusLabel.setText("Could not generate Prima Vista exercise");
            return;
        }
        String score = settings.getScorePath();
        if (score == null || score.isBlank()) return;
        loadedExerciseId = settings.getExerciseId();
        progressDirty = false;
        syncPanelFromSettings();
        loadFileFrom(new File(score));
        saveSettings();
        if (micInput == null || !micInput.isRunning()) startMic();
        armFirstNoteRun();
    }

    /** Recreate the selected exercise after the instrument (transposition) changes. */
    private void regenerateSelectedExercise() {
        String id = settings.getExerciseId();
        if (id == null || settings.hasCliOverride(SessionSettings.KEY_SCORE)) return;
        if (isPrimaVistaId(id)) {
            if (PrimaVistaLevel.fromId(id).isEmpty()) {
                settings.clearExerciseSelection();
                loadedPrimaVistaExercise = null;
            } else {
                prepareFreshPrimaVistaExercise();
            }
            return;
        }
        Optional<Exercise> exercise = ExerciseCatalog.find(id);
        if (exercise.isEmpty()) {
            settings.clearExerciseSelection();
            return;
        }
        try {
            Path file = ExerciseStore.write(exercise.get(), settings.getTunerInstrument());
            settings.selectExercise(id, file.toString());
        } catch (IOException ex) {
            System.err.println("Could not regenerate exercise: " + ex.getMessage());
        }
    }

    /** Refresh generated exercise XML at launch; settings only persist the level id. */
    private void resolveSelectedExerciseAtLaunch() {
        if (settings.hasCliOverride(SessionSettings.KEY_SCORE)) return;
        String id = settings.getExerciseId();
        if (id == null) return;
        if (isPrimaVistaId(id)) {
            if (PrimaVistaLevel.fromId(id).isEmpty()) {
                settings.clearExerciseSelection();
                return;
            }
            prepareFreshPrimaVistaExercise();
            return;
        }
        Optional<Exercise> exercise = ExerciseCatalog.find(id);
        if (exercise.isEmpty()) {
            settings.clearExerciseSelection();
            return;
        }
        try {
            Path file = ExerciseStore.write(exercise.get(), settings.getTunerInstrument());
            settings.selectExercise(id, file.toString());
        } catch (IOException ex) {
            System.err.println("Could not prepare exercise '" + id + "': " + ex.getMessage());
            settings.chooseScorePath(null);
        }
    }

    /** Main menu: Load custom picks a MusicXML file and opens it in the setup screen. */
    private void loadCustomFromMenu() {
        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile == null) {
            mainMenuView.requestMenuFocus();
            return;
        }
        settings.clearCliOverride(SessionSettings.KEY_SCORE);
        settings.rememberScore(selectedFile.getAbsolutePath());
        loadedExerciseId = null;
        loadedPrimaVistaExercise = null;
        saveSettings();
        showScreen(Screen.STARTUP);
        startupView.setStatus("Score selected \u2014 press Start session when ready");
    }

    /** Main menu: open the full-screen settings menu. */
    private void openMenuSettings() {
        showScreen(Screen.SETTINGS);
    }

    /** Play screen: open the full-screen settings menu and remember to come back here. */
    private void openSettingsFromPractice() {
        showScreen(Screen.SETTINGS);
    }

    /** Settings menu: return to the screen it was opened from. */
    private void returnFromSettings() {
        Screen target = settingsReturnScreen == null ? Screen.MENU : settingsReturnScreen;
        if (target == Screen.SETTINGS) target = Screen.MENU;
        if (target == Screen.PRACTICE && expectedNotes.isEmpty()) target = Screen.MENU;
        showScreen(target);
    }

    /** Main menu: open the tuner without changing the saved session mode. */
    private void openTunerFromMenu() {
        showScreen(Screen.TUNER);
        startMic();
    }

    /** Main menu: finish any active recording and quit. */
    private void exitApp() {
        shutdownRecording();
        if (stage != null) stage.close();
        Platform.exit();
    }

    /** Show one of the app screens and update all screen-dependent UI. */
    private void showScreen(Screen screen) {
        if (runState != RunState.IDLE && screen != Screen.PRACTICE) {
            stopPlayThrough();  // don't leave an exercise running in the background
        }
        String takeSaved = null;
        if (currentScreen == Screen.PRACTICE && screen != Screen.PRACTICE
                && takeRecorder != null && takeRecorder.isRecording()) {
            Path take = stopRecordingTake();
            updateRecordingUi();
            if (take != null) takeSaved = "Take saved to " + take;
        }
        if (screen == Screen.TUNER && currentScreen != Screen.TUNER) {
            tunerReturnScreen = currentScreen;
        }
        if (screen == Screen.SETTINGS && currentScreen != Screen.SETTINGS) {
            settingsReturnScreen = currentScreen == Screen.PRACTICE ? Screen.PRACTICE : Screen.MENU;
        }
        currentScreen = screen;
        tunerActive = screen == Screen.TUNER;
        boolean menu = screen == Screen.MENU;
        boolean library = screen == Screen.EXERCISES;
        boolean primaVista = screen == Screen.PRIMA_VISTA;
        boolean startup = screen == Screen.STARTUP;
        boolean settingsScreen = screen == Screen.SETTINGS;

        setNodeVisible(mainMenuView, menu);
        setNodeVisible(exerciseMenuView, library);
        setNodeVisible(primaVistaMenuView, primaVista);
        setNodeVisible(startupView, startup);
        setNodeVisible(settingsMenuView, settingsScreen);
        setNodeVisible(header, !startup && !menu && !library && !primaVista && !settingsScreen);
        setNodeVisible(practiceCenter, screen == Screen.PRACTICE);
        setNodeVisible(practiceFooter, screen == Screen.PRACTICE);
        setNodeVisible(tunerView, tunerActive);
        setNodeVisible(tunerFooter, tunerActive);
        tunerView.setActive(tunerActive);
        // Free practice runs the mic without scoring; scoring is active only
        // while an exercise is armed/running.
        updatePitchListenerEnabled();
        updateBackButton();

        if (menu) {
            mainMenuView.setInstrument(settings.getTunerInstrument());
            mainMenuView.setDifficulty(settings.getDifficulty());
            mainMenuView.setStatus(takeSaved);
            mainMenuView.requestMenuFocus();
            return;
        }
        if (library) {
            exerciseMenuView.setInstrument(settings.getTunerInstrument());
            exerciseMenuView.setDifficulty(settings.getDifficulty());
            exerciseMenuView.focusExercise(settings.getExerciseId());
            exerciseMenuView.refresh();
            exerciseMenuView.requestLibraryFocus();
            return;
        }
        if (primaVista) {
            primaVistaMenuView.setInstrument(settings.getTunerInstrument());
            primaVistaMenuView.setDifficulty(settings.getDifficulty());
            primaVistaMenuView.refresh();
            primaVistaMenuView.focusExercise(settings.getExerciseId());
            primaVistaMenuView.requestViewFocus();
            return;
        }
        if (startup) {
            if (takeSaved != null) startupView.setStatus(takeSaved);
            startupView.refresh();
            return;
        }
        if (settingsScreen) {
            settingsMenuView.setInstrument(settings.getTunerInstrument());
            settingsMenuView.setDifficulty(settings.getDifficulty());
            settingsMenuView.setBackLabel(settingsReturnScreen == Screen.PRACTICE
                    ? "Practice" : "Main menu");
            settingsMenuView.refresh();
            settingsMenuView.setMetronomeState(metronome != null, !expectedNotes.isEmpty());
            settingsMenuView.requestSettingsFocus();
            return;
        }
        if (tunerActive) {
            headerKickerLabel.setText("TUNER");
            titleLabel.setText("Chromatic Tuner");
            tempoLabel.setText("\u266A nearest note  \u00B7  microphone input");
            countInHeaderLabel.setText("");
            setNodeVisible(settingsBtn, false);
            if (micInput != null && !micInput.isRunning()) startMic();
            if (micInput == null || !micInput.isRunning()) {
                statusLabel.setText("Tuner \u2013 microphone unavailable");
            }
        } else {
            headerKickerLabel.setText("NOW PLAYING");
            titleLabel.setText(loadedTitle);
            updateTempoLabel();
            updateCountInHeader();
            setNodeVisible(settingsBtn, true);
            statusLabel.setText("Practice view");
        }
    }

    /** Toggle between practice and tuner (used by the tuning-fork buttons). */
    private void switchScreen() {
        showScreen(tunerActive ? Screen.PRACTICE : Screen.TUNER);
    }

    /** Leave the tuner, returning to the screen it was opened from. */
    private void returnFromTuner() {
        Screen target = tunerReturnScreen == null ? Screen.MENU : tunerReturnScreen;
        if (target == Screen.TUNER) target = Screen.MENU;
        if (target == Screen.PRACTICE && expectedNotes.isEmpty()) target = Screen.MENU;
        showScreen(target);
    }

    /** Shortcut from the setup screen: enter the tuner without a score. */
    private void openTunerFromSetup() {
        settings.setMode(SessionSettings.Mode.TUNER);
        saveSettings();
        showScreen(Screen.TUNER);
        startMic();
    }

    /**
     * Scoring is only live while a guided/first-note exercise is armed or
     * running on the practice screen. After Stop (or completion) the detector
     * must not keep consuming notes or painting results.
     */
    private void updatePitchListenerEnabled() {
        if (pitchListener == null) return;
        boolean scoring = currentScreen == Screen.PRACTICE
                && runState != RunState.IDLE
                && (activeMode == SessionSettings.Mode.GUIDED
                    || activeMode == SessionSettings.Mode.FIRST_NOTE);
        pitchListener.setEnabled(scoring);
    }

    private void updateTempoLabel() {
        if (tunerActive) {
            tempoLabel.setText("\u266A nearest note  \u00B7  microphone input");
            return;
        }
        boolean auto = settings.getTempoSource() == SessionSettings.TempoSource.AUTO;
        tempoLabel.setText(String.format("\u266A = %.0f (%s)",
                tempoBpm, auto ? "Auto-Detected" : "Manual"));
        // TODO: tempo is read from the MusicXML file today; detect it from audio.
    }

    /** Recompute the effective BPM after a tempo or score change. */
    private void updateEffectiveTempo() {
        tempoBpm = settings.getTempoSource() == SessionSettings.TempoSource.AUTO
                ? scoreTempoBpm : settings.getManualBpm();
        updateTempoLabel();
    }

    /** Persist a tuner/menu instrument change (also clears any CLI override). */
    private void onTunerInstrumentChanged(TransposingInstrument instrument) {
        if (micInput != null) micInput.setSelectedInstrument(instrument);
        settings.applyValue(SessionSettings.KEY_TUNER_INSTRUMENT, instrument.key());
        settings.clearCliOverride(SessionSettings.KEY_TUNER_INSTRUMENT);
        regenerateSelectedExercise();
        if (tunerView != null) tunerView.setInstrument(instrument);
        if (mainMenuView != null) mainMenuView.setInstrument(instrument);
        if (settingsMenuView != null) settingsMenuView.setInstrument(instrument);
        saveSettings();
    }

    /** Persist a main-menu difficulty change (also clears any CLI override). */
    private void onMenuDifficultyChanged(Difficulty difficulty) {
        settings.applyValue(SessionSettings.KEY_DIFFICULTY, difficulty.name());
        settings.clearCliOverride(SessionSettings.KEY_DIFFICULTY);
        if (pitchListener != null) pitchListener.setDifficulty(difficulty);
        if (settingsMenuView != null) settingsMenuView.setDifficulty(difficulty);
        saveSettings();
    }

    /** Persist settings unless disabled for this launch or by the user. */
    private void saveSettings() {
        if (cli != null && cli.noSave) return;
        if (settings == null) return;
        if (!settings.isRemember()) {
            // Forget the saved session, unless "off" came from a one-off CLI override.
            if (!settings.hasCliOverride(SessionSettings.KEY_REMEMBER)) {
                try {
                    Files.deleteIfExists(settingsPath);
                } catch (IOException ignored) { }
            }
            return;
        }
        try {
            settings.save(settingsPath);
        } catch (IOException ex) {
            System.err.println("Could not save settings: " + ex.getMessage());
        }
    }

    /**
     * Ask where this session's takes should go. A CLI-supplied folder is used
     * as-is for this run; otherwise the last folder is offered as the starting
     * point. Cancelling falls back to ~/Learn2PlayMusic/recordings so a take is
     * never lost just because the dialog was dismissed.
     */
    private Path prepareRecording() {
        if (settings.getMode() == SessionSettings.Mode.TUNER) {
            return null;
        }
        String saved = settings.getRecordDir();
        if (settings.hasCliOverride(SessionSettings.KEY_RECORD_DIR)
                && saved != null && !saved.isBlank()) {
            return Path.of(saved);
        }

        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Where should this session's recordings be saved?");
        if (saved != null && !saved.isBlank() && Files.isDirectory(Path.of(saved))) {
            chooser.setInitialDirectory(Path.of(saved).toFile());
        }
        File chosen = chooser.showDialog(stage);
        Path dir;
        if (chosen != null) {
            dir = chosen.toPath();
            settings.clearCliOverride(SessionSettings.KEY_RECORD_DIR);
        } else {
            dir = Path.of(System.getProperty("user.home"), "Learn2PlayMusic", "recordings");
            startupView.setStatus("Recording to default folder " + dir);
        }
        settings.applyValue(SessionSettings.KEY_RECORD_DIR, dir.toString());
        startupView.setRecordDir(dir.toString());
        saveSettings();
        return dir;
    }

    /** Finish any active take and wait for its MP3 conversion before quitting. */
    private void shutdownRecording() {
        if (progressDirty) {
            saveSettings();
            progressDirty = false;
        }
        if (takeRecorder == null) return;
        if (takeRecorder.isRecording()) {
            if (runState == RunState.ARMED) takeRecorder.cancelTake();
            else stopRecordingTake();
        }
        takeRecorder.awaitIdle();
    }

    /**
     * Stop the active take, naming the MP3 with the performance's current
     * score points when a scorer is available.
     *
     * @return the final MP3 path, or {@code null} when no take was active
     */
    private Path stopRecordingTake() {
        if (takeRecorder == null) return null;
        return pitchListener != null
                ? takeRecorder.stopTake(pitchListener.getScore())
                : takeRecorder.stopTake();
    }

    /** Discard saved settings and restore built-in defaults. */
    private void resetSettings() {
        settings.resetToDefaults();
        progressDirty = false;
        loadedExerciseId = null;
        loadedPrimaVistaExercise = null;
        if (cli != null) cli.overrides.clear();
        saveSettings();
        syncPanelFromSettings();
        if (micInput != null) micInput.setGainDb(settings.getMicGainDb());
        if (micInput != null) micInput.setSelectedInstrument(settings.getTunerInstrument());
        if (tunerView != null) tunerView.refreshSystemVolume();
        if (tunerView != null) tunerView.setInstrument(settings.getTunerInstrument());
        if (tunerView != null) tunerView.setReferencePitchHz(settings.getReferencePitchHz());
        if (mainMenuView != null) {
            mainMenuView.setInstrument(settings.getTunerInstrument());
            mainMenuView.setDifficulty(settings.getDifficulty());
        }
        if (settingsMenuView != null) {
            settingsMenuView.setInstrument(settings.getTunerInstrument());
            settingsMenuView.setDifficulty(settings.getDifficulty());
        }
        startupView.refresh();
        startupView.setStatus("Settings reset to defaults");
    }

    private void updateCountInHeader() {
        countInHeaderLabel.setText(activeMode == SessionSettings.Mode.FIRST_NOTE
                ? "Starts on first note (no count-in)"
                : "Count-in: " + barsBefore + " bars");
    }

    private void updatePlayButtonLabel() {
        playBtn.setText(activeMode == SessionSettings.Mode.FIRST_NOTE
                ? "[ \u25CF Arm first-note run ]" : "[ \u25B6 Play Through ]");
    }

    /** Disable every control that must stay fixed for the whole run. */
    private void setRunControlsDisabled(boolean disabled) {
        playBtn.setDisable(disabled);
        stopBtn.setDisable(!disabled);
    }

    /** Copy the current settings model into the settings menu and derived labels. */
    private void syncPanelFromSettings() {
        barsBefore = settings.effectiveCountInBars();
        updateCountInHeader();
        updatePlayButtonLabel();
        updateEffectiveTempo();
        if (settingsMenuView != null) {
            settingsMenuView.refresh();
        }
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
        }
    }

    // ----------------------------------------------------------------------
    // Actions
    // ----------------------------------------------------------------------

    /** Apply everything configured on the setup screen and start the session. */
    private void startSession() {
        if (currentScreen != Screen.STARTUP && currentScreen != Screen.MENU
                && currentScreen != Screen.EXERCISES
                && currentScreen != Screen.PRIMA_VISTA) return;

        if (isPrimaVistaSelected()) {
            settings.setMode(SessionSettings.Mode.FIRST_NOTE);
            settings.applyValue(SessionSettings.KEY_DIFFICULTY, Difficulty.EASY.name());
            if (!prepareFreshPrimaVistaExercise()) {
                startupView.setStatus("Could not generate Prima Vista exercise.");
                return;
            }
        }

        SessionSettings.Mode mode = settings.getMode();
        activeMode = mode;
        String score = settings.getScorePath();
        boolean hasScore = score != null && !score.isBlank() && new File(score).isFile();
        if (mode != SessionSettings.Mode.TUNER && !hasScore) {
            startupView.setStatus("Choose a score first, or open the tuner.");
            return;
        }

        Path recordingDir = settings.isRecord() ? prepareRecording() : null;
        syncPanelFromSettings();
        loadedExerciseId = settings.hasCliOverride(SessionSettings.KEY_SCORE)
                ? null : settings.getExerciseId();
        progressDirty = false;
        if (hasScore) {
            loadFileFrom(new File(score));
        }
        if (recordingDir != null) {
            try {
                takeRecorder = new TakeRecorder(micInput, recordingDir, loadedTitle);
            } catch (IOException ex) {
                takeRecorder = null;
                statusLabel.setText("Could not prepare recordings: " + ex.getMessage());
            }
        } else {
            takeRecorder = null;
        }
        saveSettings();

        if (mode == SessionSettings.Mode.TUNER) {
            showScreen(Screen.TUNER);
            startMic();
            return;
        }

        showScreen(Screen.PRACTICE);
        startMic();
        // In first-note mode the click may only start with the player's note.
        if (settings.isStartClick() && mode != SessionSettings.Mode.FIRST_NOTE) {
            startMetronome();
        }
        if (mode == SessionSettings.Mode.GUIDED && !expectedNotes.isEmpty()) {
            startPlayThrough();
        } else if (mode == SessionSettings.Mode.FIRST_NOTE && !expectedNotes.isEmpty()) {
            armFirstNoteRun();
        } else if (mode == SessionSettings.Mode.FREE) {
            statusLabel.setText("Free practice \u2013 mic and click ready");
        }

        // Capture after the screen switch so the snapshot shows the session, not setup.
        if (Boolean.getBoolean("demo.screenshot")) {
            Platform.runLater(() -> takeSnapshot(snapshotPath("scene.png").toString()));
        }
    }

    private void loadFileFrom(File selectedFile) {
        if (runState != RunState.IDLE) {
            stopPlayThrough();
        }
        try {
            Path path = selectedFile.toPath();

            // 1) Parse our own model for scoring.
            Score score = MusicXmlParser.parse(selectedFile);
            this.expectedNotes.clear();
            this.expectedNotes.addAll(score.getNotes());
            this.divisions = score.getDivisions();
            this.transposeSemitones = score.getTransposeSemitones();
            this.scoreTempoBpm = score.getTempoBpm();
            updateEffectiveTempo();

            String title = score.getTitle();
            if (title == null || title.isBlank() || title.equalsIgnoreCase("Untitled")) {
                title = selectedFile.getName();
            }
            loadedTitle = title;
            if (currentScreen == Screen.PRACTICE) {
                titleLabel.setText(title);
            }
            // Rebuild an existing recorder so new takes use the new score's title
            // (and stop any take that was running for the previous score).
            if (takeRecorder != null) {
                if (takeRecorder.isRecording()) {
                    stopRecordingTake();
                }
                Path recordingDir = takeRecorder.getOutputDir();
                try {
                    takeRecorder = new TakeRecorder(micInput, recordingDir, loadedTitle);
                } catch (IOException ex) {
                    takeRecorder = null;
                    statusLabel.setText("Could not prepare recordings: " + ex.getMessage());
                }
                updateRecordingUi();
            }

            // 2) Render the sheet music (page color stays white).
            if (isLoadedPrimaVista()) {
                primaVistaViewStartMeasure = 0;
                loadPrimaVistaChunkView(0);
            } else {
                sheetMusicView.clearAllHighlights();
                sheetMusicView.load(path, title, score.getTempoBpm());
                // Feedback indices come from the scorer's pitched-only note list.
                List<Note> pitchedNotes = new ArrayList<>();
                for (Note note : expectedNotes) {
                    if (!note.isRest) pitchedNotes.add(note);
                }
                noteElements = sheetMusicView.mapNotesToElements(pitchedNotes, divisions);
            }

            // Prepare mic pitch detection for this score (the tuner keeps listening).
            if (pitchListener != null) {
                micInput.removeListener(pitchListener);
            }
            pitchListener = new PitchProcessorListener(score);
            pitchListener.attachClock(clock);
            pitchListener.setDifficulty(settings.getDifficulty());
            updatePitchListenerEnabled();
            scoreLabel.setText(String.format("SCORE: %04.0f / %.0f",
                    0.0, pitchListener.getMaxScore()));
            pitchListener.setUiCallback(createPitchUiCallback());
            micInput.addListener(pitchListener);

            playBtn.setDisable(false);
            statusLabel.setText("Loaded " + expectedNotes.size() + " notes, " + tempoBpm + " bpm");
        } catch (Exception ex) {
            ex.printStackTrace();
            statusLabel.setText("Error loading file: " + ex.getMessage());
        }

        // Verification helper: paint a few notes to check green/red feedback.
        if (Boolean.getBoolean("demo.notes")) {
            showDemoNoteResults();
        }

    }

    /**
     * Render the visible Prima Vista chunk: the current measure plus one
     * look-ahead measure (or just the last measure on measure 16).
     */
    private void loadPrimaVistaChunkView(int startMeasure) {
        if (loadedPrimaVistaExercise == null) return;
        int notesPerMeasure = PrimaVistaGenerator.NOTES_PER_MEASURE;
        int fromNote = startMeasure * notesPerMeasure;
        int endMeasure = Math.min(PrimaVistaGenerator.MEASURE_COUNT,
                startMeasure + PrimaVistaGenerator.VISIBLE_MEASURES);
        int toNote = endMeasure * notesPerMeasure;
        try {
            List<ExerciseNote> chunkNotes = loadedPrimaVistaExercise.notes()
                    .subList(fromNote, toNote);
            Exercise chunk = new Exercise(loadedPrimaVistaExercise.id(),
                    loadedPrimaVistaExercise.title(), loadedPrimaVistaExercise.tempoBpm(),
                    loadedPrimaVistaExercise.fifths(), chunkNotes);
            Path viewPath = ExerciseStore.writeView(chunk, settings.getTunerInstrument(),
                    startMeasure == 0,
                    endMeasure == PrimaVistaGenerator.MEASURE_COUNT);
            Score chunkScore = MusicXmlParser.parse(viewPath.toFile());
            sheetMusicView.clearAllHighlights();
            sheetMusicView.load(viewPath, loadedTitle,
                    startMeasure == 0 ? scoreTempoBpm : 0.0);
            noteElements = sheetMusicView.mapNotesToElements(
                    chunkScore.getNotes(), divisions);
            primaVistaViewStartMeasure = startMeasure;
            if (scheduledPlayback != null) {
                scheduledPlayback.setDisplayOriginQuarters(startMeasure * notesPerMeasure);
                sheetMusicView.setCursorQuarters(0);
            }
        } catch (Exception ex) {
            System.err.println("Could not render Prima Vista measure view: " + ex.getMessage());
        }
    }

    private PitchProcessorListener.UiCallback createPitchUiCallback() {
        return new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double scoreValue, int streak, int maxStreak) {
                Platform.runLater(() -> {
                    scoreLabel.setText(String.format("SCORE: %04.0f / %.0f",
                            scoreValue, pitchListener.getMaxScore()));
                    double multiplier = ScoreTracker.multiplierFor(streak);
                    streakLabel.setText(String.format("STREAK: %d\u00D7 (\u00D7%.2f) \uD83D\uDD25",
                            streak, multiplier));
                });
            }

            @Override
            public void onNoteResult(int noteIndex, boolean correct, int detectedMidiNote) {
                Platform.runLater(() -> {
                    if (runState != RunState.IDLE && loadedExerciseId != null) {
                        recordRunProgress(noteIndex + 1);
                    }
                    boolean primaVista = isLoadedPrimaVista();
                    int localIndex = primaVista
                            ? noteIndex - primaVistaViewStartMeasure
                                    * PrimaVistaGenerator.NOTES_PER_MEASURE
                            : noteIndex;
                    // On Easy the cursor steps with the played notes, not the beat.
                    if (scheduledPlayback != null) {
                        scheduledPlayback.onNotePlayed(noteIndex);
                    }
                    if (localIndex >= 0 && localIndex < noteElements.size()) {
                        MusicElement element = noteElements.get(localIndex);
                        if (element != null) {
                            if (scheduledPlayback != null) {
                                scheduledPlayback.releaseHighlight(element);
                            }
                            if (settings.isShowFeedback()) {
                                if (correct) {
                                    sheetMusicView.highlight(element, Color.web("#2bbf73"));
                                } else {
                                    // Gray = expected score note, red notehead = pitch actually played.
                                    sheetMusicView.highlight(element, Color.web("#9aa0a6"));
                                    if (detectedMidiNote >= 0) {
                                        int writtenMidi = SheetMusicView.writtenMidiFromConcert(
                                                detectedMidiNote, transposeSemitones);
                                        sheetMusicView.showDetectedNote(element, writtenMidi,
                                                Color.web("#ef6b6b"));
                                    }
                                }
                            }
                        }
                    }
                    if (primaVista
                            && (noteIndex + 1) % PrimaVistaGenerator.NOTES_PER_MEASURE == 0) {
                        int nextMeasure = (noteIndex + 1)
                                / PrimaVistaGenerator.NOTES_PER_MEASURE;
                        if (nextMeasure < PrimaVistaGenerator.MEASURE_COUNT) {
                            loadPrimaVistaChunkView(nextMeasure);
                        }
                    }
                });
            }

            @Override
            public void onPerformanceComplete() {
                Platform.runLater(Main.this::onExerciseComplete);
            }

            @Override
            public void onFirstNoteDetected(double frequencyHz, double confidence,
                                            long timestampNs) {
                // Runs on the mic thread: stamp the shared clock before the
                // listener scores this onset, then hand UI work to FX.
                Main.this.onFirstNoteDetected(frequencyHz, confidence, timestampNs);
            }

            @Override
            public void onPerformanceReset() {
                Platform.runLater(() -> sheetMusicView.clearAllHighlights());
            }
        };
    }

    private void startMic() {
        if (micInput == null || micInput.isRunning()) return;
        try {
            micInput.start();
        } catch (RuntimeException ex) {
            statusLabel.setText("Mic unavailable: " + ex.getMessage());
            return;
        }
        statusLabel.setText(tunerActive ? "Tuner \u2013 listening to microphone"
                : "Mic started \u2013 play along!");
    }

    /** Create and start a metronome against the clock's current beat-1 stamp. */
    private void createAndStartMetronome(int countInBeats) {
        createAndStartMetronome(countInBeats, false);
    }

    /**
     * @param immediateFirstBeat true for a first-note-triggered run: beat 1 must
     *                           coincide with the note already played
     */
    private void createAndStartMetronome(int countInBeats, boolean immediateFirstBeat) {
        metronome = new Metronome(tempoBpm, settings.getMetronomeSound(), countInBeats, clock);
        metronome.setBeatListener(this::onBeat);
        metronome.setImmediateFirstBeat(immediateFirstBeat);
        metronome.start();
        updateMetronomeMenuState();
    }

    /**
     * Start a metronome whose beat 1 is also the origin of the shared clock.
     * Every consumer (click, count-in, cursor, scoring) therefore starts from
     * the exact same instant and tempo.
     */
    private void startMetronomeWithCountIn(int countInBeats) {
        clock.configure(tempoBpm, countInBeats);
        if (pitchListener != null) pitchListener.startPerformance();
        createAndStartMetronome(countInBeats);
    }

    private void startMetronome() {
        if (metronome != null) return;
        // Standalone click track: configure the clock but don't reset the
        // practice run's score/streak state.
        clock.configure(tempoBpm, 0);
        createAndStartMetronome(0);
        updateMetronomeMenuState();
        statusLabel.setText("Metronome started at " + tempoBpm + " bpm ("
                + settings.getMetronomeSound() + ")");
    }

    private void stopMetronome() {
        if (runState != RunState.IDLE) {
            stopPlayThrough();
            return;
        }
        if (metronome == null) return;
        metronome.stop();
        metronome = null;
        updateMetronomeMenuState();
        statusLabel.setText("Metronome stopped");
    }

    private void updateMetronomeMenuState() {
        if (settingsMenuView == null) return;
        settingsMenuView.setMetronomeState(metronome != null, !expectedNotes.isEmpty());
    }

    /** Called on every metronome beat; steps through notes when Play Through is active. */
    private void onBeat(int beatNumber) {
        Platform.runLater(() -> {
            if (runState != RunState.RUNNING || scheduledPlayback == null) return;
            int totalCountIn = barsBefore * 4;
            if (beatNumber <= totalCountIn) {
                statusLabel.setText("Count-in " + beatNumber + " / " + totalCountIn);
            } else if (beatNumber == totalCountIn + 1) {
                statusLabel.setText("Play through \u2013 play along!");
            }
            // Easy judges pitch only, so don't mark notes as "due" on a metronome
            // beat and don't move the cursor with it; the green/red result
            // colors (and, on Easy, the cursor) follow the player's notes.
            scheduledPlayback.onBeat(settings.getDifficulty() != Difficulty.EASY);
        });
    }

    /** One-click exercise: arm mic, metronome, count-in, cursor and scoring together. */
    private void startPlayThrough() {
        if (runState != RunState.IDLE) return;
        if (expectedNotes.isEmpty()) {
            statusLabel.setText("Load a score first");
            return;
        }
        if (metronome != null) {
            metronome.stop();
            metronome = null;
        }
        if (micInput == null || !micInput.isRunning()) {
            startMic();
        }

        int countInBeats = barsBefore * 4;
        startMetronomeWithCountIn(countInBeats);

        runState = RunState.RUNNING;
        scheduledPlayback = new ScheduledPlayback(
                expectedNotes, divisions, sheetMusicView, barsBefore);
        // Easy judges pitch only: the cursor must not follow the metronome.
        scheduledPlayback.setCursorFollowsPlayedNotes(
                settings.getDifficulty() == Difficulty.EASY);
        scheduledPlayback.start();
        updatePitchListenerEnabled();

        if (takeRecorder != null) {
            try {
                String takeName = takeRecorder.startTake();
                updateRecordingUi();
                statusLabel.setText("Recording " + takeName + " \u2013 play along!");
            } catch (IOException | RuntimeException ex) {
                updateRecordingUi();
                statusLabel.setText("Could not start recording: " + ex.getMessage());
            }
        }

        setRunControlsDisabled(true);

        statusLabel.setText(countInBeats > 0
                ? "Play-through armed \u2013 count-in " + barsBefore + " bars"
                : "Play through \u2013 play along!");
    }

    /**
     * First-note start: stage the mic and recording, then wait for the player's
     * first confident onset. No click, count-in or cursor runs until then.
     */
    private void armFirstNoteRun() {
        if (runState != RunState.IDLE) return;
        if (expectedNotes.isEmpty()) {
            statusLabel.setText("Load a score first");
            return;
        }
        if (metronome != null) {
            metronome.stop();
            metronome = null;
        }
        if (micInput == null || !micInput.isRunning()) {
            startMic();
        }
        if (pitchListener != null) {
            pitchListener.startPerformance();
            pitchListener.setAwaitingFirstNote(true);
        }
        // Count-in is unavailable here; beat 1 must stay unset until the note
        // arrives, so configure the clock without starting the metronome.
        clock.configure(tempoBpm, 0);
        runState = RunState.ARMED;
        updatePitchListenerEnabled();
        setRunControlsDisabled(true);

        if (takeRecorder != null) {
            try {
                String takeName = takeRecorder.startTake();
                updateRecordingUi();
                statusLabel.setText("Recording " + takeName + " \u2013 play the first note to begin");
            } catch (IOException | RuntimeException ex) {
                updateRecordingUi();
                statusLabel.setText("Could not start recording: " + ex.getMessage());
            }
        } else {
            statusLabel.setText("Waiting for the first note to begin");
        }
    }

    /** Called on the mic thread when the first onset of an armed run arrives. */
    private void onFirstNoteDetected(double frequencyHz, double confidence, long timestampNs) {
        if (runState != RunState.ARMED) return;
        // Stamp beat 1 before the listener scores this onset. The metronome's
        // first tick will call markBeatOneIfUnset and leave this stamp alone.
        clock.markBeatOneIfUnset(timestampNs);
        if (takeRecorder != null) {
            long sinceStart = timestampNs - takeRecorder.getStartedNs();
            takeRecorder.setTrimLeadNs(sinceStart - FIRST_NOTE_PRE_ROLL_NS);
        }
        Platform.runLater(this::beginFirstNoteRun);
    }

    /** Promote an armed run to RUNNING on the FX thread. */
    private void beginFirstNoteRun() {
        if (runState != RunState.ARMED) return;
        runState = RunState.RUNNING;
        // Keep the clock's trigger stamp: this creates the metronome without
        // reconfiguring the clock or resetting the scorer. Beat 1 fires at once
        // so the click and cursor line up with the note that triggered the run.
        createAndStartMetronome(0, true);
        scheduledPlayback = new ScheduledPlayback(
                expectedNotes, divisions, sheetMusicView, 0);
        scheduledPlayback.setCursorFollowsPlayedNotes(
                settings.getDifficulty() == Difficulty.EASY);
        if (isLoadedPrimaVista()) {
            scheduledPlayback.setDisplayOriginQuarters(
                    primaVistaViewStartMeasure * PrimaVistaGenerator.NOTES_PER_MEASURE);
        }
        scheduledPlayback.start();
        statusLabel.setText("Play through \u2013 play along!");
    }

    /** Remember the furthest judged note of a generated exercise's run. */
    private void recordRunProgress(int notesJudged) {
        if (loadedExerciseId == null || expectedNotes.isEmpty()) return;
        if (isPrimaVistaId(loadedExerciseId)) {
            int completedMeasures = notesJudged / PrimaVistaGenerator.NOTES_PER_MEASURE;
            double fraction = completedMeasures / (double) PrimaVistaGenerator.MEASURE_COUNT;
            if (settings.recordExerciseProgress(loadedExerciseId, fraction)) {
                progressDirty = true;
            }
            return;
        }
        int pitched = 0;
        for (Note note : expectedNotes) {
            if (!note.isRest) pitched++;
        }
        if (pitched <= 0) return;
        if (settings.recordExerciseProgress(loadedExerciseId, notesJudged / (double) pitched)) {
            progressDirty = true;
        }
    }

    /** Called on the FX thread once the scorer has judged the last note. */
    private void onExerciseComplete() {
        if (runState == RunState.IDLE) return;
        recordRunProgress(expectedNotes.size());
        stopPlayThrough(true);
    }

    private void stopPlayThrough() {
        stopPlayThrough(false);
    }

    private void stopPlayThrough(boolean completed) {
        if (runState == RunState.IDLE) return;
        boolean wasArmed = runState == RunState.ARMED;
        runState = RunState.IDLE;
        // Stop accepting mic pitches immediately; the mic itself keeps running
        // so free practice / the tuner still work.
        updatePitchListenerEnabled();
        if (pitchListener != null) pitchListener.setAwaitingFirstNote(false);
        if (scheduledPlayback != null) {
            scheduledPlayback.stop();
            scheduledPlayback = null;
        }
        if (metronome != null) {
            metronome.stop();
            metronome = null;
        }

        setRunControlsDisabled(false);
        updateMetronomeMenuState();

        sheetMusicView.setCursorQuarters(0);
        String completionText = isLoadedPrimaVista() ? "Prima Vista complete" : "Exercise complete";
        String stopMessage = completed ? completionText
                : wasArmed ? "First-note start cancelled" : "Play-through stopped";
        statusLabel.setText(stopMessage);

        if (takeRecorder != null && takeRecorder.isRecording()) {
            if (wasArmed) {
                takeRecorder.cancelTake();
            } else {
                Path take = stopRecordingTake();
                if (take != null) {
                    statusLabel.setText(completed
                            ? completionText + " \u00B7 Take saved to " + take
                            : "Take saved to " + take);
                }
            }
        }
        updateRecordingUi();
        if (progressDirty) {
            saveSettings();
            progressDirty = false;
        }
    }

    /** Colors the first few notes for screenshot verification only. */
    private void showDemoNoteResults() {
        for (int i = 0; i < Math.min(6, noteElements.size()); i++) {
            MusicElement element = noteElements.get(i);
            if (element == null) continue;
            if (i % 3 == 1) {
                sheetMusicView.highlight(element, Color.web("#9aa0a6"));
                int expectedMidi = 60;
                if (element instanceof com.sheetmusic4j.core.model.Note note) {
                    expectedMidi = note.pitch().toMidiNumber();
                } else if (element instanceof Chord chord
                        && !chord.notes().isEmpty()) {
                    expectedMidi = chord.notes().get(0).pitch().toMidiNumber();
                }
                sheetMusicView.showDetectedNote(element, expectedMidi + 2,
                        Color.web("#ef6b6b"));
            } else {
                sheetMusicView.highlight(element, Color.web("#2bbf73"));
            }
        }
    }

    /** Destination for verification snapshots, under the JVM temp directory. */
    private static Path snapshotPath(String fileName) {
        return Path.of(System.getProperty("java.io.tmpdir"), fileName);
    }

    /** Renders the current scene to a PNG file (used for headless verification). */
    private void takeSnapshot(String path) {
        try {
            Node root = scene.getRoot();
            WritableImage img = new WritableImage(
                    (int) Math.ceil(root.getBoundsInLocal().getWidth()),
                    (int) Math.ceil(root.getBoundsInLocal().getHeight()));
            root.snapshot(null, img);
            File f = new File(path);
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", f);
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
        private static final int[] HEIGHTS = {7, 11, 15, 19, 14, 10, 7, 5, 3};

        LevelMeter() {
            super(3);
            for (int height : HEIGHTS) {
                StackPane slot = new StackPane();
                slot.setPrefSize(3, 20);
                Rectangle bar = new Rectangle(3, height, Color.web("#4fd38f"));
                StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
                slot.getChildren().add(bar);
                getChildren().add(slot);
            }
            setAlignment(Pos.CENTER_LEFT);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
