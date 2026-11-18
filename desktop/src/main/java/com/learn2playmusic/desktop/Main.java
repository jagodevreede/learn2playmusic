package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.desktop.MicInput;
import com.learn2playmusic.desktop.PitchProcessorListener;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import javafx.embed.swing.SwingFXUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Paths;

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
    private ChoiceBox<Integer> barsBeforeBox;

    private Button loadBtn;
    private Button micStartBtn;
    private Button micStopBtn;
    private Button metroStartBtn;
    private Button metroStopBtn;
    private Button playBtn;
    private Button stopBtn;
    private ChoiceBox<String> tempoBox;
    private ChoiceBox<Metronome.Sound> soundBox;
    private Label statusLabel;
    private Label scoreLabel;
    private Label streakLabel;
    private Label beatLabel;
    private Label measureLabel;
    private FileChooser fileChooser;
    private MicInput micInput;
    private PitchProcessorListener pitchListener;

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        stage.setTitle("Learn2PlayMusic");

        sheetMusicView = new SheetMusicView();

        // Set up file chooser
        fileChooser = new FileChooser();
        fileChooser.setTitle("Select MusicXML file");
        fileChooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("MusicXML Files", "*.mxl", "*.xml"));

        // UI controls
        loadBtn = new Button("Load File");
        loadBtn.setOnAction(e -> loadFile());

        ChoiceBox<String> tempoBox = new ChoiceBox<>();
        tempoBox.getItems().addAll("60", "70", "80", "90", "100", "110", "120");
        tempoBox.setValue("60");
        tempoBox.setOnAction(e -> {
            try {
                tempoBpm = Double.parseDouble(tempoBox.getValue());
                if (metronome != null) {
                    // Recreate metronome at new tempo (simplest way to change tempo)
                    boolean wasRunning = metronome.isRunning();
                    if (wasRunning) stopMetronome();
                    metronome = new Metronome(tempoBpm, soundBox.getValue());
                    metronome.setBeatListener(b -> onBeat(b));
                    if (wasRunning) startMetronome();
                }
            } catch (NumberFormatException ignored) {}
        });
        this.tempoBox = tempoBox;

        soundBox = new ChoiceBox<>();
        soundBox.getItems().addAll(Metronome.Sound.values());
        soundBox.setValue(Metronome.Sound.CLICK);
        soundBox.setConverter(new javafx.util.StringConverter<Metronome.Sound>() {
            @Override
            public String toString(Metronome.Sound sound) {
                return sound == null ? "" : sound.name();
            }
            @Override
            public Metronome.Sound fromString(String string) {
                return Metronome.Sound.valueOf(string);
            }
        });

        micStartBtn = new Button("Start Mic");
        micStartBtn.setDisable(true);
        micStartBtn.setOnAction(e -> startMic());

        micStopBtn = new Button("Stop Mic");
        micStopBtn.setDisable(true);
        micStopBtn.setOnAction(e -> stopMic());

        metroStartBtn = new Button("Start Metronome");
        metroStartBtn.setDisable(true);
        metroStartBtn.setOnAction(e -> startMetronome());

        metroStopBtn = new Button("Stop Metronome");
        metroStopBtn.setDisable(true);
        metroStopBtn.setOnAction(e -> stopMetronome());

        playBtn = new Button("Play Through");
        playBtn.setDisable(true);
        playBtn.setOnAction(e -> startPlayThrough());

        stopBtn = new Button("Stop");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopPlayThrough());

        statusLabel = new Label("Ready – load a file");
        scoreLabel = new Label("Score: 0 / 1000");
        streakLabel = new Label("Streak: 0");
        beatLabel = new Label("Beat: –");
        measureLabel = new Label("Measure: –");

        HBox row1 = new HBox(10, tempoBox, soundBox);
        HBox row2 = new HBox(10, loadBtn);
        HBox row3 = new HBox(10, micStartBtn, micStopBtn);
        HBox row4 = new HBox(10, metroStartBtn, metroStopBtn);
        HBox row5 = new HBox(10, playBtn, stopBtn);
        HBox row6 = new HBox(10, barsBeforeBox);

        VBox controls = new VBox(12,
                row1, row2, row3, row4, row5, row6,
                statusLabel, scoreLabel, streakLabel, beatLabel, measureLabel);
        controls.setPadding(new Insets(10));
        controls.setSpacing(6);

        BorderPane root = new BorderPane();
        root.setLeft(controls);
        root.setCenter(sheetMusicView.getScrollPane());

        // Auto-size SheetView to viewport width (mirrors SheetDemoApp).
        // Zoom scales everything: canvas width = systemWidth * zoomFactor, so divide
        // by zoom to make rendered content exactly fill the viewport.
        sheetMusicView.getScrollPane().viewportBoundsProperty().addListener((obs, oldV, newV) -> updateSystemWidth());

        Scene scene = new Scene(root, 1400, 900);
        primaryStage.setScene(scene);

        // Set zoom BEFORE show() so the first layout pass uses the right factor
        sheetMusicView.setZoom(1.5);

        primaryStage.show();

        this.scene = scene;

        // Auto-load a file if one was passed as a command-line argument.
        // Deferred to the next pulse so the first layout pass has completed and
        // the ScrollPane's viewport bounds are valid.
        if (getParameters().getRaw().size() > 0) {
            File file = new File(getParameters().getRaw().get(0));
            Platform.runLater(() -> {
                updateSystemWidth();
                loadFileFrom(file);
            });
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
            System.out.println("Auto-scaled system width to " + w);
        }
    }

    private void loadFile() {
        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile == null) return;
        loadFileFrom(selectedFile);
    }

    private void loadFileFrom(File selectedFile) {
        try {
            Path path = selectedFile.toPath();

            // 1) Render the sheet music (sheetmusic4j)
            sheetMusicView.load(path);

            // 2) Parse our own model for scoring
            Score score = MusicXmlParser.parse(selectedFile);
            this.expectedNotes.clear();
            for (Note note : score.getNotes()) {
                expectedNotes.add(note);
            }
            this.divisions = score.getDivisions();
            this.tempoBpm = score.getTempoBpm();

            // Prepare mic pitch detection for this score
            micInput = new MicInput();
            pitchListener = new PitchProcessorListener(score);
            pitchListener.setUiCallback(new PitchProcessorListener.UiCallback() {
                @Override
                public void onScoreUpdate(double score, int streak, int maxStreak) {
                    Platform.runLater(() -> {
                        scoreLabel.setText(String.format("Score: %.0f / 1000", score));
                        streakLabel.setText(String.format("Streak: %d (max %d)", streak, maxStreak));
                    });
                }
            });
            micInput.addListener(pitchListener);

            loadBtn.setDisable(false);
            micStartBtn.setDisable(false);
            metroStartBtn.setDisable(false);
            playBtn.setDisable(false);

            statusLabel.setText("Loaded " + expectedNotes.size() + " notes, tempo=" + tempoBpm + " bpm");
            beatLabel.setText("Beat: –");
            measureLabel.setText("Measure: –");

            // Auto-screenshot for headless verification
            if (Boolean.getBoolean("demo.screenshot")) {
                takeSnapshot("/private/var/folders/rj/ft2p1x0973zb2dt2d757mchm0000gn/T/opencode/scene.png");
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            statusLabel.setText("Error loading file: " + ex.getMessage());
        }
    }

    private void startMic() {
        if (micInput == null || micInput.isRunning()) return;
        micInput.start();
        micStartBtn.setDisable(true);
        micStopBtn.setDisable(false);
        statusLabel.setText("Mic started – play along!");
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
        metronome.setBeatListener(b -> onBeat(b));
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

    /** Called by the metronome on every beat. Steps through notes when Play Through is active. */
    private void onBeat(int beatNumber) {
        Platform.runLater(() -> {
            beatLabel.setText("Beat: " + beatNumber);
            measureLabel.setText("Measure: " + ((beatNumber - 1) / 4 + 1));
            if (playing && scheduledPlayback != null) {
                scheduledPlayback.onBeat(beatNumber);
            }
        });
    }

    /** Start stepping through notes in sync with the metronome. */
    private void startPlayThrough() {
        if (metronome == null || !metronome.isRunning()) {
            statusLabel.setText("Start the metronome first");
            return;
        }
        if (playing) return;

        playing = true;
        scheduledPlayback = new ScheduledPlayback(expectedNotes, divisions, tempoBpm, sheetMusicView, barsBefore);
        scheduledPlayback.start();

        // Kick drum for the count-in lead-in (kept audible even when NONE is chosen)
        metronome.setSound(Metronome.Sound.KICK);

        playBtn.setDisable(true);
        stopBtn.setDisable(false);
        metroStartBtn.setDisable(true);
        metroStopBtn.setDisable(true);
        micStartBtn.setDisable(true);
        micStopBtn.setDisable(true);

        statusLabel.setText("Play-through active – stepping through notes on the beat");
    }

    /** Stop stepping through notes. */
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

    public static void main(String[] args) {
        launch(args);
    }
}
