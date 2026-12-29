package com.learn2playmusic.desktop;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseCatalog;
import com.learn2playmusic.core.exercise.PrimaVistaGenerator;
import com.learn2playmusic.core.exercise.PrimaVistaLevel;
import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoreTracker;
import com.learn2playmusic.desktop.audio.Metronome;
import com.learn2playmusic.desktop.audio.MicInput;
import com.learn2playmusic.desktop.audio.TakeRecorder;
import com.learn2playmusic.desktop.exercise.ExerciseStore;
import com.learn2playmusic.desktop.performance.PerformanceExporter;
import com.learn2playmusic.desktop.performance.PerformanceReport;
import com.learn2playmusic.desktop.performance.PitchProcessorListener;
import com.learn2playmusic.desktop.performance.PrimaVistaTimeBonus;
import com.learn2playmusic.desktop.playback.PlaybackClock;
import com.learn2playmusic.desktop.playback.ScheduledPlayback;
import com.learn2playmusic.desktop.settings.CliOptions;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
import com.learn2playmusic.desktop.sheet.SheetMusicView;
import com.learn2playmusic.desktop.ui.ArrowSelector;
import com.learn2playmusic.desktop.ui.ExerciseMenuView;
import com.learn2playmusic.desktop.ui.MainMenuView;
import com.learn2playmusic.desktop.ui.PerformanceSummaryView;
import com.learn2playmusic.desktop.ui.PrimaVistaMenuView;
import com.learn2playmusic.desktop.ui.SettingsMenuView;
import com.learn2playmusic.desktop.ui.TunerView;
import com.learn2playmusic.desktop.ui.UiChoices;
import com.learn2playmusic.desktop.util.UiFormatting;
import com.sheetmusic4j.core.model.Chord;
import com.sheetmusic4j.core.model.MusicElement;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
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
import javafx.stage.Popup;
import javafx.stage.Stage;
import javax.imageio.ImageIO;

/**
 * Learn2Play Music - JavaFX practice UI.
 *
 * <p>The layout follows the reference screenshot: a dark rounded panel with a
 * compact header, a white sheet-music page (intentionally NOT dark), a
 * full-screen settings menu, and a bottom score/streak/mic HUD.
 */
public class Main extends Application {

    private enum Screen { MENU, EXERCISES, PRIMA_VISTA, PRACTICE, TUNER, SETTINGS }

    /** ARMED means the run is waiting for the player's first note. */
    private enum RunState { IDLE, ARMED, RUNNING }

    private Stage stage;
    private Scene scene;
    private SheetMusicView sheetMusicView;
    private SessionSettings settings;
    private CliOptions cli;
    private java.nio.file.Path settingsPath;
    private MainMenuView mainMenuView;
    private ExerciseMenuView exerciseMenuView;
    private PrimaVistaMenuView primaVistaMenuView;
    private SettingsMenuView settingsMenuView;
    /** Generated exercise currently loaded into the scorer, or null for custom files. */
    private String loadedExerciseId;
    /** Full 16-measure Prima Vista exercise when one is loaded. */
    private Exercise loadedPrimaVistaExercise;
    /** Exact MusicXML generated for the loaded Prima Vista round (for export). */
    private String loadedPrimaVistaXml;
    /** Number of measures currently revealed on the fixed, fully-engraved Prima Vista sheet. */
    private int primaVistaRevealedMeasures = 0;
    private boolean progressDirty;
    private BorderPane header;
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
    /** True when the current/last run began by auto-arming on the first note. */
    private boolean runStartedArmed;
    private double lastViewportWidth = 0;
    private Metronome metronome;
    private ScheduledPlayback scheduledPlayback;
    private int barsBefore = 2;  // count-in bars (default 2)
    /** Count-in beats for the current run (0 for an auto-armed first-note run). */
    private int activeCountInBeats = 0;
    /** Keep a little audio before the trigger so the first note's attack survives the trim. */
    private static final long FIRST_NOTE_PRE_ROLL_NS = 40_000_000L;
    private FileChooser fileChooser;
    private MicInput micInput;
    /** Stages each scored run's audio privately; no recording UI or saved takes. */
    private TakeRecorder takeRecorder;
    private PitchProcessorListener pitchListener;
    private PerformanceExporter exporter;
    private PerformanceSummaryView summaryView;
    private SummaryState summary;
    private final Set<SummaryState> summaryStates = new LinkedHashSet<>();
    private long nextSummaryId = 1L;
    private Path lastExportDir;
    private String loadedTitle = "No score loaded";
    private boolean tunerActive = false;

    /** One completed run's summary data (temporary WAV + exact MusicXML). */
    private static final class SummaryState {
        final long id;
        final String title;
        final String musicXml;
        final TakeRecorder.Take take;
        boolean open = true;
        boolean exporting = false;
        boolean deleteWhenIdle = false;

        SummaryState(long id, String title, String musicXml, TakeRecorder.Take take) {
            this.id = id;
            this.title = title;
            this.musicXml = musicXml;
            this.take = take;
        }
    }

    // --- UI controls -------------------------------------------------------
    private Button backBtn;
    private Button settingsBtn;
    private Button tunerToggleBtn;
    private TunerView tunerView;
    private StackPane practiceCenter;
    private HBox practiceFooter;
    private HBox tunerFooter;
    private Button playBtn;
    private Button stopBtn;
    private Button restartBtn;
    private Button playClickBtn;
    private Button tempoBtn;
    private Popup tempoPopup;
    private ArrowSelector<String> popupTempoSelector;
    private ArrowSelector<Integer> popupCountInSelector;
    private ArrowSelector<Metronome.Sound> popupSoundSelector;
    private Label popupHintLabel;
    /** True once at least one note has been judged in the current run. */
    private boolean notesPlayedInRun = false;

    private Label headerKickerLabel;
    private Label titleLabel;
    private Label tempoLabel;
    private Label countInHeaderLabel;
    private Label statusLabel;
    private Label scoreLabel;
    private Label streakLabel;
    private VBox timeBonusBox;
    private Label timeBonusLabel;
    private ProgressBar timeBonusBar;
    private boolean timeBonusTimerActive = false;
    private final AnimationTimer timeBonusTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            updateLiveTimeBonus();
        }
    };

    private final LevelMeter levelMeter = new LevelMeter();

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
        micInput.setNoteCutoffDb(settings.getNoteCutoffDb());
        micInput.setNoteStartMs(settings.getNoteStartMs());
        tunerView = new TunerView(settings.getTunerInstrument(), this::onTunerInstrumentChanged,
                settings.getReferencePitchHz(), settings.getNoteCutoffDb(),
                settings.getNoteStartMs(),
                this::onNoteCutoffChanged, this::onNoteStartMsChanged, this::saveSettings);
        micInput.addListener(tunerView);
        micInput.addLevelListener(tunerView);

        fileChooser = new FileChooser();
        fileChooser.setTitle("Select MusicXML file");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("MusicXML Files", "*.mxl", "*.xml"));

        createControls();
        exporter = new PerformanceExporter();
        summaryView = new PerformanceSummaryView(new PerformanceSummaryView.Listener() {
            @Override
            public void onExport() {
                exportSummary();
            }

            @Override
            public void onRestart() {
                restartFromSummary();
            }

            @Override
            public void onClose() {
                closeSummary();
            }
        });
        setNodeVisible(summaryView, false);
        mainMenuView = new MainMenuView(settings.getTunerInstrument(), settings.getDifficulty(),
                this::onTunerInstrumentChanged, this::onMenuDifficultyChanged,
                this::openExerciseLibrary, this::openPrimaVista, this::loadCustomFromMenu,
                this::resumeCustomFromMenu,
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
        HBox headerButtons = new HBox(8, settingsBtn);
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

        // Screen switcher: menu, exercise library, practice, tuner and settings share the window.
        StackPane screens = new StackPane(practiceCenter, tunerView,
                exerciseMenuView, primaVistaMenuView, mainMenuView, settingsMenuView);
        VBox.setVgrow(screens, Priority.ALWAYS);
        StackPane footers = new StackPane(practiceFooter, tunerFooter);
        setNodeVisible(tunerView, false);
        setNodeVisible(tunerFooter, false);
        setNodeVisible(settingsMenuView, false);
        setNodeVisible(primaVistaMenuView, false);

        VBox panel = new VBox(0, header, screens, footers);
        panel.getStyleClass().add("app-panel");

        StackPane root = new StackPane(panel, summaryView);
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
        stage.setOnCloseRequest(e -> shutdownApp());
        syncPanelFromSettings();

        // Verification helpers / explicit --autostart start the session immediately.
        boolean autoStart = cli.autoStart
                || Boolean.getBoolean("demo.settings")
                || Boolean.getBoolean("demo.tuner")
                || Boolean.getBoolean("demo.screenshot")
                || Boolean.getBoolean("demo.notes")
                || Boolean.getBoolean("demo.summary");

        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isConsumed()) return;
            if (event.getCode() == KeyCode.ESCAPE) {
                if (summary != null && summary.open) {
                    closeSummary();
                    event.consume();
                } else if (tunerActive) {
                    returnFromTuner();
                    event.consume();
                } else if (currentScreen == Screen.PRACTICE) {
                    goBackFromPractice();
                    event.consume();
                } else if (currentScreen == Screen.SETTINGS) {
                    returnFromSettings();
                    event.consume();
                }
            } else if (event.getCode() == KeyCode.M
                    && currentScreen == Screen.PRACTICE
                    && !event.isMetaDown() && !event.isControlDown()
                    && !event.isAltDown() && !event.isShiftDown()
                    && (summary == null || !summary.open)) {
                togglePlayClick();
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
                if (Boolean.getBoolean("demo.settings")) {
                    showScreen(Screen.SETTINGS);
                }
                if (Boolean.getBoolean("demo.summary")) {
                    showDemoSummary();
                    javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(
                            javafx.util.Duration.millis(300));
                    pause.setOnFinished(e ->
                            takeSnapshot(snapshotPath("summary.png").toString()));
                    pause.play();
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

        // Tuning-fork icon buttons replace the old text button in the header.
        tunerToggleBtn = new Button();
        tunerToggleBtn.getStyleClass().add("tuner-toggle-button");
        tunerToggleBtn.setOnAction(e -> switchScreen());

        tunerToggleBtn.setGraphic(tuningForkGlyph());

        headerKickerLabel = label("PRACTICE STUDIO", "header-kicker");
        titleLabel = label(loadedTitle, "title-label");
        tempoLabel = label("\u266A = \u2013", "subtitle-label");
        countInHeaderLabel = label("Count-in: " + barsBefore + " bars", "header-meta");

        statusLabel = label("Ready \u2013 load a file", "footer-status");
        scoreLabel = label("SCORE: 0000 / 1000", "score-label");
        streakLabel = label("STREAK: 0\u00D7 (\u00D71.00) \uD83D\uDD25", "streak-label");

        playBtn = new Button("\u25B6 Play Through");
        playBtn.getStyleClass().add("primary-button");
        playBtn.setDisable(true);
        playBtn.setOnAction(e -> {
            if (isLoadedPrimaVista() && runState == RunState.IDLE) {
                startPrimaVistaReplay();
            } else if (activeMode == SessionSettings.Mode.FIRST_NOTE) {
                if (runState == RunState.ARMED) {
                    startCountInThenRun();
                } else {
                    armFirstNoteRun();
                }
            } else {
                startPlayThrough();
            }
        });

        stopBtn = new Button("\u25A0 Stop");
        stopBtn.getStyleClass().add("secondary-button");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopFromStopButton());

        restartBtn = new Button("\u21BB Restart");
        restartBtn.getStyleClass().add("secondary-button");
        restartBtn.setDisable(true);
        restartBtn.setOnAction(e -> restartRun());

        playClickBtn = new Button();
        playClickBtn.getStyleClass().addAll("secondary-button", "metronome-control");
        playClickBtn.setOnAction(e -> togglePlayClick());

        tempoBtn = new Button();
        tempoBtn.getStyleClass().addAll("secondary-button", "metronome-control");
        tempoBtn.setOnAction(e -> toggleTempoPopup());

        createTempoPopup();
        updateMetronomeControls();
    }

    private void createTempoPopup() {
        tempoPopup = new Popup();
        tempoPopup.setAutoFix(true);
        tempoPopup.setAutoHide(true);
        tempoPopup.setHideOnEscape(true);
        tempoPopup.setConsumeAutoHidingEvents(true);

        popupTempoSelector = new ArrowSelector<>("TEMPO",
                UiChoices.tempoOptions(settings), UiChoices::tempoLabel, 170);
        popupTempoSelector.setOnChanged(this::applyTempoValue);

        popupCountInSelector = new ArrowSelector<>("COUNT-IN",
                UiChoices.COUNT_IN_OPTIONS, UiChoices::countInLabel, 170);
        popupCountInSelector.setOnChanged(this::applyCountInBars);

        popupSoundSelector = new ArrowSelector<>("CLICK SOUND",
                UiChoices.CLICK_SOUNDS, UiChoices::soundLabel, 170);
        popupSoundSelector.setOnChanged(this::applyMetronomeSound);

        Label heading = label("METRONOME", "metronome-popup-title");
        popupHintLabel = label("", "metronome-popup-hint");
        popupHintLabel.setWrapText(true);
        VBox content = new VBox(8, heading,
                popupTempoSelector, popupCountInSelector, popupSoundSelector, popupHintLabel);
        content.getStyleClass().add("metronome-popup");
        content.setPrefWidth(320);
        content.setMaxWidth(320);
        content.getStylesheets().add(getClass().getResource(
                "/com/learn2playmusic/desktop/app.css").toExternalForm());
        tempoPopup.getContent().add(content);
    }

    private SettingsMenuView.Listener createSettingsMenuListener() {
        return new SettingsMenuView.Listener() {
            @Override
            public void onBack() {
                returnFromSettings();
            }

            @Override
            public void onTempoChanged(String tempoValue) {
                applyTempoValue(tempoValue);
            }

            @Override
            public void onMetronomeSoundChanged(Metronome.Sound sound) {
                applyMetronomeSound(sound);
            }

            @Override
            public void onCountInChanged(int bars) {
                applyCountInBars(bars);
            }

            @Override
            public void onNoteStartMsChanged(int noteStartMs) {
                Main.this.onNoteStartMsChanged(noteStartMs);
            }

            @Override
            public void onNoteStartCommitted() {
                saveSettings();
            }

            @Override
            public void onMetronomeStart() {
                startMetronome();
            }

            @Override
            public void onMetronomeStop() {
                stopMetronome();
            }

            @Override
            public void onResetDefaults() {
                resetSettings();
            }
        };
    }

    private HBox createFooter() {
        HBox runButtons = new HBox(10, playBtn, stopBtn, restartBtn);
        runButtons.setAlignment(Pos.CENTER_LEFT);
        HBox metronomeButtons = new HBox(8, playClickBtn, tempoBtn);
        metronomeButtons.setAlignment(Pos.CENTER_LEFT);
        HBox transportRow = new HBox(18, runButtons, metronomeButtons);
        transportRow.setAlignment(Pos.CENTER_LEFT);
        VBox transport = new VBox(5, transportRow, statusLabel);
        timeBonusLabel = label("TIME BONUS +" + PrimaVistaTimeBonus.MAX_BONUS
                + " / " + PrimaVistaTimeBonus.MAX_BONUS, "time-bonus-label");
        timeBonusBar = new ProgressBar(1.0);
        timeBonusBar.getStyleClass().add("time-bonus-bar");
        timeBonusBar.setPrefWidth(190);
        timeBonusBar.setMaxWidth(Region.USE_PREF_SIZE);
        timeBonusBar.setPrefHeight(7);
        timeBonusBar.setMaxHeight(7);
        timeBonusBox = new VBox(3, timeBonusLabel, timeBonusBar);
        timeBonusBox.setAlignment(Pos.CENTER);
        setNodeVisible(timeBonusBox, false);
        VBox scoreBox = new VBox(3, scoreLabel, streakLabel, timeBonusBox);
        scoreBox.getStyleClass().add("hud-card");
        scoreBox.setAlignment(Pos.CENTER);
        scoreBox.setMaxWidth(Region.USE_PREF_SIZE);
        scoreBox.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane scoreArea = new StackPane(scoreBox);
        HBox.setHgrow(scoreArea, Priority.ALWAYS);

        VBox meterBox = new VBox(3, levelMeter, label("\u221250c | 0 | +50c", "meter-scale"));
        meterBox.setAlignment(Pos.CENTER);

        HBox right = new HBox(12, tunerToggleBtn, meterBox);
        right.setAlignment(Pos.CENTER_RIGHT);

        HBox footer = new HBox(18, transport, scoreArea, right);
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    private HBox createTunerFooter() {
        Label hint = label("CLOSEST NOTE  \u00B7  CENTS DEVIATION  \u00B7  \u25CF GREEN = IN TUNE",
                "footer-status");
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setAlignment(Pos.CENTER);

        HBox footer = new HBox(hint);
        footer.getStyleClass().add("footer");
        footer.setAlignment(Pos.CENTER);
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
    /** Menu/library selection: switching scores always abandons a completed summary. */
    private void selectExercise(Exercise exercise) {
        try {
            closeSummary();
            loadedExerciseId = null;
            loadedPrimaVistaXml = null;
            loadedPrimaVistaExercise = null;
            Path file = ExerciseStore.write(exercise, settings.getTunerInstrument());
            settings.selectExercise(exercise.id(), file.toString());
            // Exercises always arm on the first played note.
            settings.setMode(SessionSettings.Mode.FIRST_NOTE);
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
            loadedPrimaVistaXml = Files.readString(file, StandardCharsets.UTF_8);
            return true;
        } catch (IOException ex) {
            System.err.println("Could not generate Prima Vista exercise: " + ex.getMessage());
            loadedPrimaVistaXml = null;
            return false;
        }
    }

    /** Play button in Prima Vista: every run gets a new random 16 measures. */
    private void startPrimaVistaReplay() {
        if (runState != RunState.IDLE || !isPrimaVistaSelected()) return;
        closeSummary();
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

    /** Main menu: Load custom picks a MusicXML file and starts it on the practice screen. */
    private void loadCustomFromMenu() {
        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile == null) {
            mainMenuView.requestMenuFocus();
            return;
        }
        String customPath = selectedFile.toPath().toAbsolutePath().normalize().toString();
        settings.clearCliOverride(SessionSettings.KEY_SCORE);
        settings.rememberScore(customPath);
        settings.setMode(SessionSettings.Mode.FIRST_NOTE);
        loadedExerciseId = null;
        loadedPrimaVistaExercise = null;
        loadedPrimaVistaXml = null;
        closeSummary();
        saveSettings();
        startSession();
    }

    /** Main menu: Resume reopens the last custom score from the beginning. */
    private void resumeCustomFromMenu() {
        String path = resumableCustomScorePath();
        if (path == null) {
            refreshCustomResumeMenu();
            mainMenuView.setStatus("Resume score is no longer available");
            mainMenuView.requestMenuFocus();
            return;
        }
        settings.clearCliOverride(SessionSettings.KEY_SCORE);
        settings.rememberScore(path);
        settings.setMode(SessionSettings.Mode.FIRST_NOTE);
        loadedExerciseId = null;
        loadedPrimaVistaExercise = null;
        loadedPrimaVistaXml = null;
        closeSummary();
        saveSettings();
        startSession();
    }

    /** Path of the most recently loaded custom score if it still exists. */
    private String resumableCustomScorePath() {
        List<String> recent = settings.getRecentScores();
        if (recent.isEmpty()) return null;
        String path = recent.get(0);
        if (path == null || path.isBlank()) return null;
        try {
            return Files.isRegularFile(Path.of(path)) ? path : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Refresh the main-menu Resume entry from the last custom score. */
    private void refreshCustomResumeMenu() {
        if (mainMenuView == null || settings == null) return;
        String path = resumableCustomScorePath();
        if (path == null) {
            mainMenuView.setResumeAvailable(false, null, null);
            return;
        }
        String fileName = path;
        try {
            fileName = Path.of(path).getFileName().toString();
        } catch (RuntimeException ignored) { }
        String detail = "Reopen \"" + fileName + "\" from the beginning\n" + path;
        mainMenuView.setResumeAvailable(true, fileName, detail);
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

    /** Main menu: finish exports/cleanup and quit. */
    private void exitApp() {
        shutdownApp();
        if (stage != null) stage.close();
        Platform.exit();
    }

    /** Show one of the app screens and update all screen-dependent UI. */
    private void showScreen(Screen screen) {
        hideTempoPopup();
        if (currentScreen != screen) closeSummary();
        if (runState != RunState.IDLE && screen != Screen.PRACTICE) {
            stopPlayThrough();  // don't leave an exercise running in the background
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
        boolean settingsScreen = screen == Screen.SETTINGS;

        setNodeVisible(mainMenuView, menu);
        setNodeVisible(exerciseMenuView, library);
        setNodeVisible(primaVistaMenuView, primaVista);
        setNodeVisible(settingsMenuView, settingsScreen);
        setNodeVisible(header, !menu && !library && !primaVista && !settingsScreen);
        setNodeVisible(practiceCenter, screen == Screen.PRACTICE);
        setNodeVisible(practiceFooter, screen == Screen.PRACTICE);
        setNodeVisible(tunerView, tunerActive);
        setNodeVisible(tunerFooter, tunerActive);
        tunerView.setActive(tunerActive);
        // Free practice runs the mic without scoring; scoring is active only
        // while an exercise is armed/running.
        updatePitchListenerEnabled();
        updateBackButton();
        updateTimeBonusForScreen(screen);

        if (menu) {
            mainMenuView.setInstrument(settings.getTunerInstrument());
            mainMenuView.setDifficulty(settings.getDifficulty());
            refreshCustomResumeMenu();
            mainMenuView.setStatus(null);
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
        if (pitchListener != null) pitchListener.setTempoBpm(tempoBpm);
        updateTempoLabel();
        updateMetronomeControls();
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

    /** Live update while dragging the tuner cutoff line; committed/saved on release. */
    private void onNoteCutoffChanged(double cutoffDb) {
        settings.setNoteCutoffDb(cutoffDb);
        settings.clearCliOverride(SessionSettings.KEY_NOTE_CUTOFF);
        if (micInput != null) micInput.setNoteCutoffDb(cutoffDb);
    }

    /** Live update while dragging the note-start slider; committed/saved on release. */
    private void onNoteStartMsChanged(int noteStartMs) {
        settings.setNoteStartMs(noteStartMs);
        settings.clearCliOverride(SessionSettings.KEY_NOTE_START_MS);
        if (micInput != null) micInput.setNoteStartMs(noteStartMs);
        if (tunerView != null && tunerView.getNoteStartMs() != noteStartMs) {
            tunerView.setNoteStartMs(noteStartMs);
        }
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

    // ----------------------------------------------------------------------
    // Completion summary, temporary audio and export
    // ----------------------------------------------------------------------

    /** Show the summary for a run and retain its staged WAV until closed. */
    private void showSummary(PerformanceReport report, TakeRecorder.Take take,
                             boolean completed) {
        if (report == null) return;
        hideTempoPopup();
        closeSummary();
        String xml = isLoadedPrimaVista() ? loadedPrimaVistaXml : null;
        SummaryState state = new SummaryState(nextSummaryId++, loadedTitle, xml, take);
        summaryStates.add(state);
        summary = state;
        summaryView.showReport(report, isLoadedPrimaVista(), completed,
                take != null, xml != null && !xml.isEmpty());
        setNodeVisible(summaryView, true);
        summaryView.requestFocus();
        if (report.hasTimeBonus()) {
            showFrozenTimeBonus(report);
        } else {
            hideTimeBonus();
        }
    }

    /** Close the overlay and release the staged audio once no export is using it. */
    private void closeSummary() {
        SummaryState state = summary;
        if (state == null) {
            setNodeVisible(summaryView, false);
            return;
        }
        summary = null;
        state.open = false;
        setNodeVisible(summaryView, false);
        cleanupSummaryState(state);
        if (currentScreen == Screen.PRACTICE && isLoadedPrimaVista()
                && runState == RunState.IDLE) {
            setNodeVisible(timeBonusBox, true);
            resetTimeBonusDisplay();
        }
    }

    private void cleanupSummaryState(SummaryState state) {
        if (state == null) return;
        if (state.exporting) {
            state.deleteWhenIdle = true;
            return;
        }
        if (state.take != null) state.take.delete();
        summaryStates.remove(state);
    }

    /** Export every available artifact for the open summary into a chosen folder. */
    private void exportSummary() {
        SummaryState state = summary;
        if (state == null || !state.open || state.exporting) return;
        boolean hasAudio = state.take != null;
        boolean hasXml = state.musicXml != null && !state.musicXml.isEmpty();
        if (!hasAudio && !hasXml) return;

        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Export this performance to\u2026");
        Path initial = initialExportDirectory();
        if (initial != null && Files.isDirectory(initial)) {
            chooser.setInitialDirectory(initial.toFile());
        }
        File chosen = chooser.showDialog(stage);
        if (chosen == null) return;
        Path destination = chosen.toPath();
        lastExportDir = destination;
        state.exporting = true;
        summaryView.setExporting(true);
        summaryView.setExportStatus("Exporting to " + destination + "\u2026", false);

        Path wav = state.take != null ? state.take.wav() : null;
        long trimLeadNs = state.take != null ? state.take.trimLeadNs() : 0L;
        exporter.exportAsync(destination, state.title, state.musicXml, wav, trimLeadNs)
                .whenComplete((result, error) -> Platform.runLater(() -> {
                    state.exporting = false;
                    boolean stillCurrent = summary == state && state.open;
                    if (stillCurrent) {
                        summaryView.setExporting(false);
                        if (error != null) {
                            Throwable cause = error.getCause() != null ? error.getCause() : error;
                            summaryView.setExportStatus("Export failed: " + cause.getMessage(), true);
                        } else {
                            String names = result.files().stream()
                                    .map(path -> path.getFileName().toString())
                                    .reduce((a, b) -> a + ", " + b).orElse("");
                            summaryView.setExportStatus("Exported " + names + " to " + destination, false);
                            summaryView.setExporting(false);
                        }
                    }
                    if (state.deleteWhenIdle || !state.open) {
                        cleanupSummaryState(state);
                    }
                }));
    }

    private Path initialExportDirectory() {
        if (lastExportDir != null && Files.isDirectory(lastExportDir)) return lastExportDir;
        Path recordings = Path.of(System.getProperty("user.home"), "Learn2PlayMusic", "recordings");
        if (Files.isDirectory(recordings)) return recordings;
        return Path.of(System.getProperty("user.home"));
    }

    /** Cancel active staging, wait for exports, and remove temp WAVs before quitting. */
    private void shutdownApp() {
        hideTempoPopup();
        stopTimeBonusTimer();
        closeSummary();
        // Cancel staging before stopping the mic so the private take is
        // discarded rather than finalized.
        if (takeRecorder != null && takeRecorder.isRecording()) {
            takeRecorder.cancelTake();
        }
        // Stop every run/audio worker (metronome scheduler, play-through,
        // mic capture) so none of them outlives the JavaFX application.
        runState = RunState.IDLE;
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
        if (micInput != null) {
            micInput.stop();
        }
        if (progressDirty) {
            saveSettings();
            progressDirty = false;
        }
        if (exporter != null) {
            exporter.close();
        }
        for (SummaryState state : List.copyOf(summaryStates)) {
            state.exporting = false;
            cleanupSummaryState(state);
        }
    }

    /** Discard saved settings and restore built-in defaults. */
    private void resetSettings() {
        closeSummary();
        settings.resetToDefaults();
        progressDirty = false;
        loadedExerciseId = null;
        loadedPrimaVistaExercise = null;
        loadedPrimaVistaXml = null;
        if (cli != null) cli.overrides.clear();
        saveSettings();
        syncPanelFromSettings();
        if (metronome != null) {
            metronome.setSound(settings.getMetronomeSound());
            metronome.setClickEnabled(settings.isPlayClick());
        }
        if (micInput != null) {
            micInput.setGainDb(settings.getMicGainDb());
            micInput.setSelectedInstrument(settings.getTunerInstrument());
            micInput.setNoteCutoffDb(settings.getNoteCutoffDb());
            micInput.setNoteStartMs(settings.getNoteStartMs());
        }
        if (tunerView != null) {
            tunerView.refreshSystemVolume();
            tunerView.setInstrument(settings.getTunerInstrument());
            tunerView.setReferencePitchHz(settings.getReferencePitchHz());
            tunerView.setNoteCutoffDb(settings.getNoteCutoffDb());
            tunerView.setNoteStartMs(settings.getNoteStartMs());
        }
        if (mainMenuView != null) {
            mainMenuView.setInstrument(settings.getTunerInstrument());
            mainMenuView.setDifficulty(settings.getDifficulty());
        }
        if (settingsMenuView != null) {
            settingsMenuView.setInstrument(settings.getTunerInstrument());
            settingsMenuView.setDifficulty(settings.getDifficulty());
            settingsMenuView.refresh();
        }
    }

    private void updateCountInHeader() {
        countInHeaderLabel.setText(activeMode == SessionSettings.Mode.FIRST_NOTE
                ? "Starts on first note \u00B7 count-in " + barsBefore + " bars"
                : "Count-in: " + barsBefore + " bars");
    }

    private void updatePlayButtonLabel() {
        if (playBtn == null) return;
        if (activeMode == SessionSettings.Mode.FIRST_NOTE && runState == RunState.ARMED) {
            playBtn.setText(barsBefore > 0
                    ? "\u25B6 Start count-in" : "\u25B6 Start now");
        } else if (activeMode == SessionSettings.Mode.FIRST_NOTE) {
            playBtn.setText("\u25CF Arm first-note run");
        } else {
            playBtn.setText("\u25B6 Play Through");
        }
    }

    /** Apply a tempo choice from the settings menu or the footer popup. */
    private void applyTempoValue(String tempoValue) {
        settings.applyValue(SessionSettings.KEY_TEMPO, tempoValue);
        settings.clearCliOverride(SessionSettings.KEY_TEMPO);
        updateEffectiveTempo();
        // A running standalone metronome must restart so beat 1 and the shared
        // clock move to the new tempo. Active runs lock the tempo control.
        if (metronome != null && metronome.isRunning() && runState == RunState.IDLE) {
            stopMetronome();
            startMetronome();
        }
        updateMetronomeControls();
        saveSettings();
    }

    /** Change the click sound, updating a running metronome live. */
    private void applyMetronomeSound(Metronome.Sound sound) {
        if (sound == null) return;
        settings.applyValue(SessionSettings.KEY_METRO_SOUND, sound.name());
        settings.clearCliOverride(SessionSettings.KEY_METRO_SOUND);
        if (metronome != null) metronome.setSound(sound);
        updateMetronomeControls();
        saveSettings();
    }

    /** Change count-in bars; the new value applies to the next run. */
    private void applyCountInBars(int bars) {
        settings.applyValue(SessionSettings.KEY_COUNT_IN, Integer.toString(bars));
        settings.clearCliOverride(SessionSettings.KEY_COUNT_IN);
        barsBefore = settings.getCountInBars();
        updateCountInHeader();
        updatePlayButtonLabel();
        updateMetronomeControls();
        saveSettings();
    }

    /** Footer toggle / M shortcut: mute normal beats without stopping run timing. */
    private void togglePlayClick() {
        if (settings == null) return;
        setPlayClick(!settings.isPlayClick(), true);
    }

    private void setPlayClick(boolean on, boolean announce) {
        settings.applyValue(SessionSettings.KEY_PLAY_CLICK, Boolean.toString(on));
        settings.clearCliOverride(SessionSettings.KEY_PLAY_CLICK);
        if (metronome != null) metronome.setClickEnabled(on);
        updateMetronomeControls();
        saveSettings();
        if (announce && statusLabel != null) {
            statusLabel.setText(on ? "Metronome click on" : "Metronome click off");
        }
    }

    /** Open/close the compact tempo, count-in and click-sound popup. */
    private void toggleTempoPopup() {
        if (tempoPopup == null || tempoBtn == null) return;
        if (tempoPopup.isShowing()) {
            tempoPopup.hide();
            return;
        }
        refreshTempoPopup();
        Bounds bounds = tempoBtn.localToScreen(tempoBtn.getBoundsInLocal());
        if (bounds == null) return;
        Node content = tempoPopup.getContent().get(0);
        content.applyCss();
        double popupHeight = content.prefHeight(320);
        double gap = 8;
        Rectangle2D buttonRect = new Rectangle2D(bounds.getMinX(), bounds.getMinY(),
                bounds.getWidth(), bounds.getHeight());
        javafx.stage.Screen screen = javafx.stage.Screen.getScreensForRectangle(buttonRect).stream()
                .findFirst().orElse(javafx.stage.Screen.getPrimary());
        Rectangle2D visual = screen.getVisualBounds();
        double y = bounds.getMaxY() + gap;
        if (y + popupHeight > visual.getMaxY()) {
            // Open above the button when the footer is close to the screen bottom.
            y = Math.max(visual.getMinY(), bounds.getMinY() - gap - popupHeight);
        }
        tempoPopup.show(tempoBtn, bounds.getMinX(), y);
    }

    private void hideTempoPopup() {
        if (tempoPopup != null) tempoPopup.hide();
    }

    private void refreshTempoPopup() {
        if (popupTempoSelector == null) return;
        popupTempoSelector.setValues(UiChoices.tempoOptions(settings));
        String tempoValue = settings.getTempoSource() == SessionSettings.TempoSource.AUTO
                ? UiChoices.AUTO_TEMPO : UiFormatting.trimNumber(settings.getManualBpm());
        popupTempoSelector.setValue(tempoValue);
        popupCountInSelector.setValue(settings.getCountInBars());
        popupSoundSelector.setValue(settings.getMetronomeSound());
        boolean locked = runState != RunState.IDLE;
        popupTempoSelector.setDisable(locked);
        if (popupHintLabel != null) {
            popupHintLabel.setText(locked
                    ? "Tempo is locked during a run. Count-in applies to the next run."
                    : "Count-in applies to the next run \u00B7 sound changes live.");
        }
    }

    /** Keep the footer metronome controls (and an open popup) in sync with settings. */
    private void updateMetronomeControls() {
        if (playClickBtn != null) {
            boolean on = settings != null && settings.isPlayClick();
            playClickBtn.setText("\u2669 Play click: " + (on ? "On" : "Off"));
            playClickBtn.getStyleClass().remove("metronome-click-on");
            if (on) playClickBtn.getStyleClass().add("metronome-click-on");
            setTooltipText(playClickBtn, (on
                    ? "Mute the click during play (M). "
                    : "Turn the click on during play (M). ")
                    + "Count-in stays audible.");
        }
        if (tempoBtn != null) {
            int bpm = (int) Math.round(tempoBpm);
            tempoBtn.setText(bpm + " BPM \u25BE");
            setTooltipText(tempoBtn, "Change tempo, count-in and click sound");
        }
        if (tempoPopup != null && tempoPopup.isShowing()) {
            refreshTempoPopup();
        }
    }

    /** Enable/disable the transport controls for the current run state. */
    private void updateRunControls() {
        if (playBtn == null) return;
        boolean idle = runState == RunState.IDLE;
        boolean armed = runState == RunState.ARMED;
        boolean running = runState == RunState.RUNNING;
        boolean firstNote = activeMode == SessionSettings.Mode.FIRST_NOTE;
        boolean hasScore = !expectedNotes.isEmpty();
        boolean playAvailable = hasScore && (idle || (firstNote && armed));
        playBtn.setDisable(!playAvailable);
        stopBtn.setDisable(idle);
        if (restartBtn != null) {
            restartBtn.setDisable(!(running && notesPlayedInRun));
        }
        updatePlayButtonLabel();
        if (tempoPopup != null && tempoPopup.isShowing()) refreshTempoPopup();
    }

    /** Copy the current settings model into the settings menu and derived labels. */
    private void syncPanelFromSettings() {
        barsBefore = settings.effectiveCountInBars();
        updateCountInHeader();
        updateRunControls();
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

    /** Apply the current settings and start the session. */
    private void startSession() {
        if (currentScreen != Screen.MENU
                && currentScreen != Screen.EXERCISES
                && currentScreen != Screen.PRIMA_VISTA) return;

        if (isPrimaVistaSelected()) {
            settings.setMode(SessionSettings.Mode.FIRST_NOTE);
            settings.applyValue(SessionSettings.KEY_DIFFICULTY, Difficulty.EASY.name());
            if (!prepareFreshPrimaVistaExercise()) {
                statusLabel.setText("Could not generate Prima Vista exercise.");
                return;
            }
        }

        SessionSettings.Mode mode = settings.getMode();
        activeMode = mode;
        String score = settings.getScorePath();
        boolean hasScore = score != null && !score.isBlank() && new File(score).isFile();
        if (mode != SessionSettings.Mode.TUNER && !hasScore) {
            statusLabel.setText("Choose a score first, or open the tuner.");
            return;
        }

        syncPanelFromSettings();
        loadedExerciseId = settings.hasCliOverride(SessionSettings.KEY_SCORE)
                ? null : settings.getExerciseId();
        progressDirty = false;
        if (hasScore) {
            loadFileFrom(new File(score));
        }
        saveSettings();

        if (mode == SessionSettings.Mode.TUNER) {
            showScreen(Screen.TUNER);
            startMic();
            if (Boolean.getBoolean("demo.screenshot")) {
                javafx.animation.PauseTransition pause =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(300));
                pause.setOnFinished(e -> takeSnapshot(snapshotPath("scene.png").toString()));
                pause.play();
            }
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

        // Capture after the screen switch so the snapshot shows the session.
        if (Boolean.getBoolean("demo.screenshot")) {
            Platform.runLater(() -> {
                if (Boolean.getBoolean("demo.notes")) showDemoNoteResults();
                javafx.animation.PauseTransition pause =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(300));
                pause.setOnFinished(e -> takeSnapshot(snapshotPath("scene.png").toString()));
                pause.play();
            });
        }
    }

    private void loadFileFrom(File selectedFile) {
        closeSummary();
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

            // 2) Render the sheet music (page color stays white).
            sheetMusicView.clearAllHighlights();
            sheetMusicView.load(path, title, score.getTempoBpm());
            // Feedback indices come from the scorer's pitched-only note list.
            List<Note> pitchedNotes = new ArrayList<>();
            for (Note note : expectedNotes) {
                if (!note.isRest) pitchedNotes.add(note);
            }
            noteElements = sheetMusicView.mapNotesToElements(pitchedNotes, divisions);
            if (isLoadedPrimaVista()) {
                primaVistaRevealedMeasures = Math.min(PrimaVistaGenerator.VISIBLE_MEASURES,
                        PrimaVistaGenerator.MEASURE_COUNT);
                revealPrimaVistaMeasures(primaVistaRevealedMeasures);
            } else {
                primaVistaRevealedMeasures = 0;
                sheetMusicView.revealAll();
            }

            // Prepare mic pitch detection for this score (the tuner keeps listening).
            if (pitchListener != null) {
                micInput.removeListener(pitchListener);
            }
            PitchProcessorListener listener = new PitchProcessorListener(score);
            pitchListener = listener;
            listener.attachClock(clock);
            listener.setDifficulty(settings.getDifficulty());
            listener.setTitle(loadedTitle);
            listener.setTempoBpm(tempoBpm);
            updatePitchListenerEnabled();
            scoreLabel.setText(String.format("SCORE: %04.0f / %.0f",
                    0.0, listener.getMaxScore()));
            listener.setUiCallback(createPitchUiCallback(listener));
            micInput.addListener(listener);

            updateRunControls();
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

    /** Reveal measures 1..count on the already-engraved 16-measure sheet without reflow. */
    private void revealPrimaVistaMeasures(int count) {
        int clamped = Math.max(1, Math.min(PrimaVistaGenerator.MEASURE_COUNT, count));
        double revealQuarters = clamped * (double) PrimaVistaGenerator.NOTES_PER_MEASURE - 0.01;
        sheetMusicView.setRevealQuarters(revealQuarters);
    }

    private void applyNoteFeedback(int index, boolean correct, int detectedMidiNote) {
        if (index < 0 || index >= noteElements.size()) return;
        MusicElement element = noteElements.get(index);
        if (element == null) return;
        if (scheduledPlayback != null) {
            scheduledPlayback.releaseHighlight(element);
        }
        if (!settings.isShowFeedback()) return;
        if (correct) {
            sheetMusicView.highlight(element, Color.web("#2bbf73"));
        } else {
            // Gray = expected score note, red notehead = pitch actually played.
            sheetMusicView.highlight(element, Color.web("#9aa0a6"));
            if (detectedMidiNote >= 0) {
                int writtenMidi = SheetMusicView.writtenMidiFromConcert(
                        detectedMidiNote, transposeSemitones);
                sheetMusicView.showDetectedNote(element, writtenMidi, Color.web("#ef6b6b"));
            }
        }
    }

    private PitchProcessorListener.UiCallback createPitchUiCallback(
            PitchProcessorListener source) {
        return new PitchProcessorListener.UiCallback() {
            @Override
            public void onScoreUpdate(double scoreValue, int streak, int maxStreak) {
                Platform.runLater(() -> {
                    if (source != pitchListener) return;
                    double max = source.getMaxScore();
                    scoreLabel.setText(String.format("SCORE: %04.0f / %.0f", scoreValue, max));
                    double multiplier = ScoreTracker.multiplierFor(streak);
                    streakLabel.setText(String.format("STREAK: %d\u00D7 (\u00D7%.2f) \uD83D\uDD25",
                            streak, multiplier));
                });
            }

            @Override
            public void onNoteResult(int noteIndex, boolean correct, int detectedMidiNote) {
                Platform.runLater(() -> {
                    if (source != pitchListener) return;
                    if (runState != RunState.IDLE && !notesPlayedInRun) {
                        notesPlayedInRun = true;
                        updateRunControls();
                    }
                    if (runState != RunState.IDLE && loadedExerciseId != null) {
                        // Prima Vista progress is score-based; other generated
                        // exercises still track furthest judged note.
                        recordRunProgress(noteIndex + 1);
                    }
                    boolean primaVista = isLoadedPrimaVista();
                    // On Easy the cursor steps with the played notes, not the beat.
                    if (scheduledPlayback != null) {
                        scheduledPlayback.onNotePlayed(noteIndex);
                    }
                    applyNoteFeedback(noteIndex, correct, detectedMidiNote);
                    if (primaVista
                            && (noteIndex + 1) % PrimaVistaGenerator.NOTES_PER_MEASURE == 0) {
                        int completedMeasures = (noteIndex + 1)
                                / PrimaVistaGenerator.NOTES_PER_MEASURE;
                        int desiredVisible = Math.min(PrimaVistaGenerator.MEASURE_COUNT,
                                completedMeasures + PrimaVistaGenerator.VISIBLE_MEASURES);
                        if (desiredVisible > primaVistaRevealedMeasures) {
                            primaVistaRevealedMeasures = desiredVisible;
                            revealPrimaVistaMeasures(desiredVisible);
                        }
                    }
                });
            }

            @Override
            public void onPerformanceComplete() {
                Platform.runLater(() -> {
                    if (source == pitchListener) {
                        Main.this.onExerciseComplete(source.getReport());
                    }
                });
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
                Platform.runLater(() -> {
                    if (source == pitchListener) sheetMusicView.clearAllHighlights();
                });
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
        // Muting only silences normal beats: beat events, cursor and count-in keep going.
        metronome.setClickEnabled(settings.isPlayClick());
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
        // Explicitly starting the click track always makes it audible.
        if (!settings.isPlayClick()) setPlayClick(true, false);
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
            int totalCountIn = activeCountInBeats;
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

    /** Privately stage this scored run's audio for on-demand export from its summary. */
    private void startRunStaging() {
        if (micInput == null || !micInput.isRunning()) return;
        if (takeRecorder == null) takeRecorder = new TakeRecorder(micInput);
        try {
            if (!takeRecorder.isRecording()) takeRecorder.startTake();
        } catch (IOException | RuntimeException ex) {
            System.err.println("Could not stage audio for export: " + ex.getMessage());
        }
    }

    /** Show and reset the HUD time-bonus meter for a Prima Vista run; hide it otherwise. */
    private void startTimeBonusRun() {
        if (!isLoadedPrimaVista()) {
            hideTimeBonus();
            return;
        }
        if (timeBonusBox != null) setNodeVisible(timeBonusBox, true);
        resetTimeBonusDisplay();
        if (!timeBonusTimerActive) {
            timeBonusTimerActive = true;
            timeBonusTimer.start();
        }
    }

    private void stopTimeBonusTimer() {
        if (timeBonusTimerActive) {
            timeBonusTimer.stop();
            timeBonusTimerActive = false;
        }
    }

    private void hideTimeBonus() {
        stopTimeBonusTimer();
        if (timeBonusBox != null) setNodeVisible(timeBonusBox, false);
    }

    private void updateTimeBonusForScreen(Screen screen) {
        if (screen == Screen.PRACTICE && isLoadedPrimaVista()) {
            if (timeBonusBox != null) setNodeVisible(timeBonusBox, true);
            resetTimeBonusDisplay();
        } else {
            hideTimeBonus();
        }
    }

    private void resetTimeBonusDisplay() {
        if (timeBonusBar != null) timeBonusBar.setProgress(1.0);
        if (timeBonusLabel != null) {
            timeBonusLabel.setText("TIME BONUS +" + PrimaVistaTimeBonus.MAX_BONUS
                    + " / " + PrimaVistaTimeBonus.MAX_BONUS);
        }
    }

    private void updateLiveTimeBonus() {
        if (!isLoadedPrimaVista() || runState == RunState.IDLE) {
            stopTimeBonusTimer();
            return;
        }
        long elapsedMs = pitchListener == null ? 0L
                : pitchListener.getElapsedPlayedMs(System.nanoTime());
        if (timeBonusBar != null) {
            timeBonusBar.setProgress(PrimaVistaTimeBonus.fractionFor(elapsedMs));
        }
        if (timeBonusLabel != null) {
            int bonus = PrimaVistaTimeBonus.bonusFor(elapsedMs);
            timeBonusLabel.setText("TIME BONUS +" + bonus
                    + " / " + PrimaVistaTimeBonus.MAX_BONUS);
        }
    }

    /** Freeze the HUD meter at the completed run's scored bonus. */
    private void showFrozenTimeBonus(PerformanceReport report) {
        stopTimeBonusTimer();
        if (timeBonusBox == null || report == null) return;
        setNodeVisible(timeBonusBox, true);
        timeBonusBar.setProgress(PrimaVistaTimeBonus.fractionFor(report.totalPlayedMs()));
        timeBonusLabel.setText("TIME BONUS +" + report.timeBonus()
                + " / " + report.timeBonusMax());
    }

    /** One-click exercise: arm mic, metronome, count-in, cursor and scoring together. */
    private void startPlayThrough() {
        if (runState != RunState.IDLE) return;
        if (expectedNotes.isEmpty()) {
            statusLabel.setText("Load a score first");
            return;
        }
        closeSummary();
        if (metronome != null) {
            metronome.stop();
            metronome = null;
        }
        if (micInput == null || !micInput.isRunning()) {
            startMic();
        }
        startRunStaging();

        int countInBeats = barsBefore * 4;
        activeCountInBeats = countInBeats;
        startMetronomeWithCountIn(countInBeats);

        notesPlayedInRun = false;
        runStartedArmed = false;
        runState = RunState.RUNNING;
        scheduledPlayback = new ScheduledPlayback(
                expectedNotes, divisions, sheetMusicView, barsBefore);
        // Easy judges pitch only: the cursor must not follow the metronome.
        scheduledPlayback.setCursorFollowsPlayedNotes(
                settings.getDifficulty() == Difficulty.EASY);
        scheduledPlayback.start();
        updatePitchListenerEnabled();
        startTimeBonusRun();

        updateRunControls();

        statusLabel.setText(countInBeats > 0
                ? "Play-through armed \u2013 count-in " + barsBefore + " bars"
                : "Play through \u2013 play along!");
    }

    /**
     * First-note start: stage the mic and temporary audio, then wait for the
     * player's first confident onset. No click, count-in or cursor runs until then.
     */
    private void armFirstNoteRun() {
        if (runState != RunState.IDLE) return;
        if (expectedNotes.isEmpty()) {
            statusLabel.setText("Load a score first");
            return;
        }
        closeSummary();
        if (metronome != null) {
            metronome.stop();
            metronome = null;
        }
        if (micInput == null || !micInput.isRunning()) {
            startMic();
        }
        startRunStaging();
        if (pitchListener != null) {
            pitchListener.startPerformance();
            pitchListener.setAwaitingFirstNote(true);
        }
        // Count-in is unavailable here; beat 1 must stay unset until the note
        // arrives, so configure the clock without starting the metronome.
        activeCountInBeats = 0;
        clock.configure(tempoBpm, 0);
        notesPlayedInRun = false;
        runStartedArmed = true;
        runState = RunState.ARMED;
        updatePitchListenerEnabled();
        startTimeBonusRun();
        updateRunControls();

        statusLabel.setText("Waiting for the first note to begin");
    }

    /** Called on the mic thread when the first onset of an armed run arrives. */
    private void onFirstNoteDetected(double frequencyHz, double confidence, long timestampNs) {
        if (runState != RunState.ARMED) return;
        // Stamp beat 1 before the listener scores this onset. The metronome's
        // first tick will call markBeatOneIfUnset and leave this stamp alone.
        clock.markBeatOneIfUnset(timestampNs);
        if (takeRecorder != null && takeRecorder.isRecording()) {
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
        scheduledPlayback.start();
        updateRunControls();
        statusLabel.setText("Play through \u2013 play along!");
    }

    /** Armed first-note run: pressing Play starts a count-in, then plays through. */
    private void startCountInThenRun() {
        if (runState == RunState.ARMED) stopPlayThrough(false, null);
        if (runState != RunState.IDLE) return;
        startPlayThrough();
    }

    /**
     * Restart the run the same way it began after at least one note was played:
     * an auto-armed run re-arms for the first note, while a count-in/Play
     * Through run starts that way again.
     */
    private void restartRun() {
        if (runState != RunState.RUNNING || !notesPlayedInRun) return;
        boolean rearm = runStartedArmed;
        stopPlayThrough(false, null);
        closeSummary();
        if (rearm) {
            armFirstNoteRun();
        } else {
            startPlayThrough();
        }
    }

    /** Summary screen: close it and start the exercise again from the beginning. */
    private void restartFromSummary() {
        if (runState != RunState.IDLE) return;
        if (isLoadedPrimaVista()) {
            startPrimaVistaReplay();
            return;
        }
        boolean rearm = runStartedArmed;
        closeSummary();
        if (expectedNotes.isEmpty()) return;
        if (rearm) {
            armFirstNoteRun();
        } else {
            startPlayThrough();
        }
    }

    /** Remember the furthest judged note of a non-Prima-Vista generated exercise. */
    private void recordRunProgress(int notesJudged) {
        if (loadedExerciseId == null || expectedNotes.isEmpty()) return;
        if (isPrimaVistaId(loadedExerciseId)) return; // score-based progress handles it
        int pitched = 0;
        for (Note note : expectedNotes) {
            if (!note.isRest) pitched++;
        }
        if (pitched <= 0) return;
        if (settings.recordExerciseProgress(loadedExerciseId, notesJudged / (double) pitched)) {
            progressDirty = true;
        }
    }

    /** Prima Vista progress is the best score / maximum score for that register. */
    private void recordPrimaVistaProgress(double score, double maxScore) {
        if (loadedExerciseId == null || !isPrimaVistaId(loadedExerciseId)) return;
        if (!(maxScore > 0.0) || !Double.isFinite(score)) return;
        double fraction = Math.max(0.0, Math.min(1.0, score / maxScore));
        if (settings.recordExerciseProgress(loadedExerciseId, fraction)) {
            progressDirty = true;
        }
    }

    /** Called on the FX thread once the final note has been released. */
    private void onExerciseComplete(PerformanceReport report) {
        if (runState == RunState.IDLE) return;
        PerformanceReport finalReport = report != null
                ? report : (pitchListener != null ? pitchListener.getReport() : null);
        if (finalReport != null && isLoadedPrimaVista()) {
            finalReport = finalReport.withTimeBonus(
                    PrimaVistaTimeBonus.bonusFor(finalReport.totalPlayedMs()),
                    PrimaVistaTimeBonus.MAX_BONUS,
                    PrimaVistaTimeBonus.IDEAL_DURATION_MS);
        }
        if (finalReport != null) {
            recordPrimaVistaProgress(finalReport.score(), finalReport.maxScore());
        }
        stopPlayThrough(true, finalReport);
    }

    /** Stop button: end a running run immediately and open its summary. */
    private void stopFromStopButton() {
        if (runState == RunState.IDLE) return;
        PerformanceReport stoppedReport = null;
        if (runState == RunState.RUNNING && pitchListener != null) {
            stoppedReport = pitchListener.stopPerformance(System.nanoTime());
        }
        stopPlayThrough(false, stoppedReport);
    }

    private void stopPlayThrough() {
        stopPlayThrough(false, null);
    }

    private void stopPlayThrough(boolean completed, PerformanceReport report) {
        if (runState == RunState.IDLE) return;
        boolean wasArmed = runState == RunState.ARMED;
        runState = RunState.IDLE;
        activeCountInBeats = 0;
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

        if (completed && report != null && report.hasTimeBonus()) {
            showFrozenTimeBonus(report);
        } else if (!completed && isLoadedPrimaVista()
                && currentScreen == Screen.PRACTICE) {
            stopTimeBonusTimer();
            setNodeVisible(timeBonusBox, true);
            resetTimeBonusDisplay();
        } else {
            hideTimeBonus();
        }

        notesPlayedInRun = false;
        updateRunControls();
        updateMetronomeMenuState();

        sheetMusicView.setCursorQuarters(0);
        String completionText = isLoadedPrimaVista() ? "Prima Vista complete" : "Exercise complete";
        String stopMessage = completed ? completionText
                : wasArmed ? "First-note start cancelled" : "Play-through stopped";
        statusLabel.setText(stopMessage);

        TakeRecorder.Take summaryTake = null;
        if (takeRecorder != null && takeRecorder.isRecording()) {
            if (report != null && !wasArmed) {
                summaryTake = takeRecorder.stopTake();
            } else {
                takeRecorder.cancelTake();
            }
        }
        if (report != null) {
            if (completed && report.maxScore() > 0) {
                statusLabel.setText(String.format("%s \u00B7 %.0f / %.0f",
                        completionText, report.score(), report.maxScore()));
            }
            showSummary(report, summaryTake, completed);
        }
        if (progressDirty) {
            saveSettings();
            progressDirty = false;
        }
    }

    /** Shows a fabricated completed run for screenshot verification only. */
    private void showDemoSummary() {
        int[] midi = {60, 61, 62, 63, 64, 65, 66, 65, 64, 63, 62, 61};
        List<PerformanceReport.NoteResult> notes = new ArrayList<>();
        for (int i = 0; i < midi.length; i++) {
            boolean wrongPitch = i == 5;
            int detected = wrongPitch ? midi[i] + 2 : midi[i];
            int cents = wrongPitch ? 180 : (i % 4 == 0 ? -6 : i % 4 == 1 ? 4 : i % 4 == 2 ? -9 : 7);
            int timing = i == 0 ? 0 : (i % 3 == 0 ? 38 : i % 3 == 1 ? -22 : 15);
            notes.add(new PerformanceReport.NoteResult(i + 1, i / 4 + 1,
                    midi[i], detected, midiFrequency(midi[i]), midiFrequency(detected),
                    cents, timing, i * 500, 450, 430 - (i % 3) * 15,
                    !wrongPitch, !wrongPitch, Math.abs(timing) <= 30, true,
                    wrongPitch ? 0.0 : 0.9));
        }
        PerformanceReport report = new PerformanceReport(
                "Chromatic Scale (One Octave)", Difficulty.EASY, 0.0, 72.0,
                55.0, 60.0, 5, 6120, notes);
        summaryView.showReport(report, false, true, true, false);
        setNodeVisible(summaryView, true);
    }

    private static double midiFrequency(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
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
