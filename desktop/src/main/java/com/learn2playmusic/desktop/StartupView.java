package com.learn2playmusic.desktop;

import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.core.scoring.Difficulty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Session setup screen shown when the app launches. Everything that used to be
 * scattered across the header, settings panel and footer can be configured
 * here before a session starts. Values come from (and are written back to) a
 * shared {@link SessionSettings} instance, so the in-session settings panel
 * stays in sync.
 */
public final class StartupView extends VBox {

    private static final String AUTO_TEMPO = "Auto (from score)";
    private static final String[] TEMPOS = {
            "60", "70", "80", "90", "100", "110", "120", "140", "160", "180", "200"
    };

    private final SessionSettings settings;
    private final FileChooser fileChooser;
    private final Runnable onChanged;
    private final Runnable onStart;
    private final Runnable onTuner;
    private final Runnable onReset;

    private final Map<String, Label> cliTags = new HashMap<>();
    private final Map<SessionSettings.Mode, ToggleButton> modeButtons = new LinkedHashMap<>();
    private final VBox recentBox = new VBox(3);
    private final Label statusLabel = label("", "hint-label");
    private final Label badgeLabel = label("", "start-badge");
    private final Label scoreSummary = label("No score selected", "score-summary");
    private final Label tempoNote = label("", "hint-label");
    private final CheckBox startMicBox = checkBox("Start mic automatically", SessionSettings.KEY_START_MIC);
    private final CheckBox startClickBox = checkBox("Start click track", SessionSettings.KEY_START_CLICK);
    private final CheckBox feedbackBox = checkBox("Note feedback colours", SessionSettings.KEY_FEEDBACK);
    private final CheckBox rememberBox = checkBox("Remember these settings", SessionSettings.KEY_REMEMBER);
    private final CheckBox recordBox = checkBox("Record each play-through (MP3)", SessionSettings.KEY_RECORD);
    private final Label recordDirLabel = label("(asks when the session starts)", "settings-label");
    private final ChoiceBox<String> tempoBox = new ChoiceBox<>();
    private final ChoiceBox<Metronome.Sound> soundBox = new ChoiceBox<>();
    private final ChoiceBox<String> countInBox = new ChoiceBox<>();
    private final ChoiceBox<Difficulty> difficultyBox = new ChoiceBox<>();
    private final TextField bpmField = numberField();
    // TODO rows stay read-only placeholders, just like the in-session settings panel.
    private final Label pitchValue = label("\u00b150\u00a2", "settings-label");
    private final Label timingValue = label("\u00b130ms", "settings-label");
    private final Label refPitchValue = label("440 Hz  (A4)", "settings-label");
    private final Button startBtn = new Button("[ \u25B6 Start session ]");

    private final ToggleGroup modeGroup = new ToggleGroup();
    private SessionSettings.Mode lastMode = SessionSettings.Mode.GUIDED;
    private boolean refreshing = false;

    public StartupView(SessionSettings settings, FileChooser fileChooser,
                       Runnable onChanged, Runnable onStart, Runnable onTuner, Runnable onReset) {
        this.settings = settings;
        this.fileChooser = fileChooser;
        this.onChanged = onChanged;
        this.onStart = onStart;
        this.onTuner = onTuner;
        this.onReset = onReset;

        getStyleClass().add("start-screen");
        VBox.setVgrow(this, Priority.ALWAYS);

        getChildren().addAll(createHeader(), createScrollContent(), createFooter());
        buildControls();
        refresh();
    }

    // ----------------------------------------------------------------------
    // Construction
    // ----------------------------------------------------------------------

    private Node createHeader() {
        VBox header = new VBox(4);
        header.getStyleClass().add("start-header");
        Label title = label("Learn2Play Music  \u2014  Session setup", "start-title");
        Label subtitle = label("Set everything up before you play. Last used settings are restored automatically.",
                "subtitle-label");
        HBox titleRow = new HBox(12, title, badgeLabel);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        header.getChildren().addAll(titleRow, subtitle);
        return header;
    }

    private Node createScrollContent() {
        VBox content = new VBox(12);
        content.getStyleClass().add("start-content");
        content.getChildren().addAll(
                scoreCard(),
                modeCard(),
                tempoCard(),
                difficultyCard(),
                audioCard(),
                appearanceCard());

        ScrollPane scroll = new ScrollPane(content);
        scroll.getStyleClass().add("start-scroll");
        scroll.setFitToWidth(true);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private Node createFooter() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button resetBtn = bracketButton("[ Reset to defaults ]", onReset);
        Button tunerBtn = bracketButton("[ Open tuner ]", onTuner);

        startBtn.getStyleClass().add("primary-button");
        startBtn.setOnAction(e -> onStart.run());

        HBox footer = new HBox(10, statusLabel, spacer, resetBtn, tunerBtn, startBtn);
        footer.getStyleClass().add("start-footer");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    private VBox scoreCard() {
        VBox card = card("01  SCORE");
        Button chooseBtn = bracketButton("[ \uD83D\uDCC1 Choose score\u2026 ]", this::chooseScore);
        HBox top = new HBox(12, chooseBtn, tagLabel(SessionSettings.KEY_SCORE));
        top.setAlignment(Pos.CENTER_LEFT);

        scoreSummary.setWrapText(true);
        scoreSummary.setMaxWidth(720);
        card.getChildren().addAll(top, scoreSummary, sectionLabel("Recent scores"), recentBox);
        return card;
    }

    private VBox modeCard() {
        VBox card = card("02  SESSION MODE");
        HBox buttons = new HBox(4);
        buttons.getStyleClass().add("mode-switch");
        for (SessionSettings.Mode mode : SessionSettings.Mode.values()) {
            ToggleButton b = new ToggleButton(switch (mode) {
                case GUIDED -> "Guided practice";
                case FREE -> "Free practice";
                case FIRST_NOTE -> "Start on first note";
                case TUNER -> "Tuner only";
            });
            b.getStyleClass().add("mode-button");
            b.setToggleGroup(modeGroup);
            b.setUserData(mode);
            modeButtons.put(mode, b);
            buttons.getChildren().add(b);
        }
        HBox row = new HBox(12, buttons, tagLabel(SessionSettings.KEY_MODE));
        row.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().addAll(row,
                label("Guided: count-in + play-through + scoring. Start on first note: guided scoring"
                                + " with no count-in \u2014 play the first note to begin. Free: mic and click, no scoring.",
                        "hint-label"),
                namedRow("Start behaviour", new HBox(18, startMicBox, startClickBox), null));
        return card;
    }

    private VBox tempoCard() {
        VBox card = card("03  TEMPO & CLICK");
        tempoBox.getItems().add(AUTO_TEMPO);
        tempoBox.getItems().addAll(TEMPOS);
        soundBox.getItems().addAll(Metronome.Sound.values());
        soundBox.setConverter(new StringConverter<>() {
            @Override public String toString(Metronome.Sound s) { return s == null ? "" : s.name(); }
            @Override public Metronome.Sound fromString(String s) { return Metronome.Sound.valueOf(s); }
        });
        countInBox.getItems().addAll("0 bars", "1 bar", "2 bars", "4 bars");

        HBox tempoControl = new HBox(8, tempoBox, label("BPM", "settings-label"), bpmField,
                tagLabel(SessionSettings.KEY_TEMPO));
        HBox soundControl = new HBox(8, soundBox, tagLabel(SessionSettings.KEY_METRO_SOUND));
        HBox countControl = new HBox(8, countInBox, tagLabel(SessionSettings.KEY_COUNT_IN));

        card.getChildren().addAll(
                namedRow("Tempo", tempoControl, null),
                namedRow("Metronome", soundControl, null),
                namedRow("Count-in", countControl, null),
                tempoNote);
        return card;
    }

    private VBox difficultyCard() {
        VBox card = card("04  DIFFICULTY & JUDGING");
        difficultyBox.getItems().addAll(Difficulty.values());
        difficultyBox.setConverter(new StringConverter<>() {
            @Override public String toString(Difficulty d) {
                if (d == null) return "";
                String n = d.name().toLowerCase();
                return Character.toUpperCase(n.charAt(0)) + n.substring(1);
            }
            @Override public Difficulty fromString(String s) { return Difficulty.valueOf(s.toUpperCase()); }
        });

        card.getChildren().addAll(
                namedRow("Difficulty", new HBox(8, difficultyBox,
                        tagLabel(SessionSettings.KEY_DIFFICULTY)), null),
                label("Easy: right note only (cap 500)  \u00b7  Medium: forgiving timing (750)  \u00b7  Hard: real tempo (1000)",
                        "hint-label"),
                sectionLabel("Advanced judging (available in a later version)"),
                namedRow("Pitch window", new HBox(8,
                        pitchValue, todo("Adjustable"),
                        tagLabel(SessionSettings.KEY_PITCH_CENTS)), null),
                namedRow("Timing window", new HBox(8,
                        timingValue, todo("Adjustable"),
                        tagLabel(SessionSettings.KEY_TIMING_MS)), null));
        return card;
    }

    private VBox audioCard() {
        VBox card = card("05  AUDIO & HARDWARE");
        card.getChildren().addAll(
                namedRow("Input device", new HBox(8,
                        label("System default", "settings-label"), todo("Device selection"),
                        tagLabel(SessionSettings.KEY_MIC_DEVICE)), null),
                namedRow("Reference pitch", new HBox(8, refPitchValue,
                        tagLabel(SessionSettings.KEY_REF_PITCH)), null),
                namedRow("Recording", new HBox(8, recordBox,
                        tagLabel(SessionSettings.KEY_RECORD)), null),
                namedRow("Save takes to", new HBox(8, recordDirLabel,
                        tagLabel(SessionSettings.KEY_RECORD_DIR)), null),
                label("TODO: input gain \u00b7 click volume \u00b7 latency calibration", "hint-label"));
        return card;
    }

    private VBox appearanceCard() {
        VBox card = card("06  APPEARANCE");
        card.getChildren().addAll(
                namedRow("Sheet theme", new HBox(8,
                        label("Light", "settings-label"), todo("Dark theme"),
                        tagLabel(SessionSettings.KEY_THEME)), null),
                namedRow("Zoom", new HBox(8,
                        label("Fit width", "settings-label"), todo("Fixed zoom"),
                        tagLabel(SessionSettings.KEY_ZOOM)), null),
                namedRow("Feedback", new HBox(8, feedbackBox,
                        tagLabel(SessionSettings.KEY_FEEDBACK)), null),
                namedRow("Persistence", new HBox(8, rememberBox,
                        tagLabel(SessionSettings.KEY_REMEMBER)), null),
                label("// settings can also be changed later in the Settings panel", "hint-label"));
        return card;
    }

    private void buildControls() {
        refreshing = true;
        try {
            tempoBox.setOnAction(e -> {
                if (refreshing) return;
                String v = tempoBox.getValue();
                if (AUTO_TEMPO.equals(v)) {
                    // TempoSource is read-only in the model; manual BPM stays as a fallback.
                    settings.applyValue(SessionSettings.KEY_TEMPO, "auto");
                } else {
                    settings.applyValue(SessionSettings.KEY_TEMPO, v);
                    if (!v.equals(bpmField.getText())) {
                        refreshing = true;
                        try {
                            bpmField.setText(v);
                        } finally {
                            refreshing = false;
                        }
                    }
                }
                settings.clearCliOverride(SessionSettings.KEY_TEMPO);
                syncTempoNote();
                changed();
            });
            bpmField.textProperty().addListener((obs, oldV, v) -> {
                if (refreshing) return;
                try {
                    settings.applyValue(SessionSettings.KEY_TEMPO, v);
                    settings.clearCliOverride(SessionSettings.KEY_TEMPO);
                    ensureTempoItem(v);
                    tempoBox.setValue(v);
                    changed();
                } catch (IllegalArgumentException ignored) {
                    // Keep typing until the value is valid.
                }
            });
            soundBox.setOnAction(e -> {
                if (refreshing) return;
                settings.applyValue(SessionSettings.KEY_METRO_SOUND, soundBox.getValue().name());
                settings.clearCliOverride(SessionSettings.KEY_METRO_SOUND);
                changed();
            });
            countInBox.setOnAction(e -> {
                if (refreshing) return;
                settings.applyValue(SessionSettings.KEY_COUNT_IN,
                        countInBox.getValue().replace(" bars", "").replace(" bar", ""));
                settings.clearCliOverride(SessionSettings.KEY_COUNT_IN);
                changed();
            });
            difficultyBox.setOnAction(e -> {
                if (refreshing) return;
                settings.applyValue(SessionSettings.KEY_DIFFICULTY, difficultyBox.getValue().name());
                settings.clearCliOverride(SessionSettings.KEY_DIFFICULTY);
                changed();
            });
            modeGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
                if (refreshing) return;
                if (newT == null) {
                    modeGroup.selectToggle(modeButtons.get(lastMode));
                    return;
                }
                lastMode = (SessionSettings.Mode) newT.getUserData();
                settings.setMode(lastMode);
                settings.clearCliOverride(SessionSettings.KEY_MODE);
                updateCountInAvailability();
                updateStartButton();
                changed();
            });

            bindCheckBox(startMicBox, SessionSettings.KEY_START_MIC);
            bindCheckBox(startClickBox, SessionSettings.KEY_START_CLICK);
            bindCheckBox(feedbackBox, SessionSettings.KEY_FEEDBACK);
            bindCheckBox(rememberBox, SessionSettings.KEY_REMEMBER);
            bindCheckBox(recordBox, SessionSettings.KEY_RECORD);
        } finally {
            refreshing = false;
        }
    }

    private void bindCheckBox(CheckBox box, String key) {
        box.selectedProperty().addListener((obs, o, v) -> {
            if (refreshing) return;
            settings.applyValue(key, Boolean.toString(v));
            settings.clearCliOverride(key);
            changed();
        });
    }

    // ----------------------------------------------------------------------
    // Public API
    // ----------------------------------------------------------------------

    /** Reload all controls from the shared settings model. */
    public void refresh() {
        refreshing = true;
        try {
            badgeLabel.setText(settings.hasAnyCliOverride() ? "CLI overrides active"
                    : !settings.getRecentScores().isEmpty()
                            ? "Last used settings restored" : "First run");

            setScoreSummary(settings.getScorePath());
            rebuildRecents();

            lastMode = settings.getMode();
            modeButtons.get(lastMode).setSelected(true);

            startMicBox.setSelected(settings.isStartMic());
            startClickBox.setSelected(settings.isStartClick());
            feedbackBox.setSelected(settings.isShowFeedback());
            rememberBox.setSelected(settings.isRemember());
            recordBox.setSelected(settings.isRecord());
            setRecordDir(settings.getRecordDir());

            String bpm = trimNumber(settings.getManualBpm());
            ensureTempoItem(bpm);
            bpmField.setText(bpm);
            tempoBox.setValue(settings.getTempoSource() == SessionSettings.TempoSource.AUTO
                    ? AUTO_TEMPO : bpm);
            soundBox.setValue(settings.getMetronomeSound());
            countInBox.setValue(countInLabel(settings.getCountInBars()));
            updateCountInAvailability();
            difficultyBox.setValue(settings.getDifficulty());
            syncTempoNote();

            pitchValue.setText("\u00b1" + settings.getPitchCents() + "\u00a2");
            timingValue.setText("\u00b1" + settings.getTimingMs() + "ms");
            refPitchValue.setText(trimNumber(settings.getReferencePitchHz()) + " Hz  (A4)");
            updateTags();
            updateStartButton();
        } finally {
            refreshing = false;
        }
    }

    public void setStatus(String text) {
        statusLabel.setText(text);
    }

    /** Update the folder shown on the setup screen after a session chooser. */
    public void setRecordDir(String dir) {
        recordDirLabel.setText(dir == null || dir.isBlank()
                ? "(asks when the session starts)" : dir);
    }

    // ----------------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------------

    private void changed() {
        updateTags();
        if (onChanged != null) onChanged.run();
    }

    private void chooseScore() {
        File file = fileChooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (file == null) return;
        settings.clearCliOverride(SessionSettings.KEY_SCORE);
        settings.rememberScore(file.getAbsolutePath());
        setScoreSummary(file.getAbsolutePath());
        rebuildRecents();
        updateTags();
        updateStartButton();
        setStatus("Score selected \u2014 press Start session when ready");
        if (onChanged != null) onChanged.run();
    }

    private void setScoreSummary(String path) {
        if (path == null || path.isBlank()) {
            scoreSummary.setText("No score selected");
            return;
        }
        File file = new File(path);
        if (!file.isFile()) {
            scoreSummary.setText(path + "  (file not found)");
            return;
        }
        try {
            Score score = MusicXmlParser.parse(file);
            String title = score.getTitle();
            if (title == null || title.isBlank() || title.equalsIgnoreCase("Untitled")) {
                title = file.getName();
            }
            scoreSummary.setText(title + "\n" + file.getName() + "  \u00b7  "
                    + score.getNotes().size() + " notes  \u00b7  "
                    + score.getMeasures().size() + " bars  \u00b7  \u266a = "
                    + Math.round(score.getTempoBpm()));
        } catch (Exception ex) {
            scoreSummary.setText(file.getName() + "  (could not read score: " + ex.getMessage() + ")");
        }
    }

    private void rebuildRecents() {
        recentBox.getChildren().clear();
        if (settings.getRecentScores().isEmpty()) {
            recentBox.getChildren().add(label("(none yet)", "hint-label"));
            return;
        }
        for (String path : settings.getRecentScores()) {
            File file = new File(path);
            Button b = bracketButton("[ " + file.getName() + " ]", () -> {
                settings.clearCliOverride(SessionSettings.KEY_SCORE);
                settings.setScorePath(path);
                setScoreSummary(path);
                updateTags();
                updateStartButton();
                setStatus("Score selected \u2014 press Start session when ready");
                if (onChanged != null) onChanged.run();
            });
            b.setTooltip(new javafx.scene.control.Tooltip(path));
            recentBox.getChildren().add(b);
        }
    }

    /** First-note start has no count-in; keep the saved value for other modes. */
    private void updateCountInAvailability() {
        boolean available = settings.isCountInAvailable();
        countInBox.setDisable(!available);
        countInBox.setTooltip(available ? null
                : new javafx.scene.control.Tooltip(
                        "Count-in is not available when starting on the first note."));
    }

    private void syncTempoNote() {
        if (settings.getTempoSource() == SessionSettings.TempoSource.AUTO) {
            tempoNote.setText("Auto uses the tempo engraved in the score.");
            bpmField.setDisable(true);
        } else {
            tempoNote.setText("Manual tempo overrides the score (20\u2013300 bpm).");
            bpmField.setDisable(false);
        }
    }

    private void updateStartButton() {
        boolean needsScore = settings.getMode() != SessionSettings.Mode.TUNER;
        String path = settings.getScorePath();
        boolean hasScore = path != null && !path.isBlank() && new File(path).isFile();
        startBtn.setDisable(needsScore && !hasScore);
        if (needsScore && !hasScore) {
            setStatus("Choose a score, or open the tuner without one.");
        }
    }

    private void ensureTempoItem(String value) {
        if (value != null && !tempoBox.getItems().contains(value)) {
            tempoBox.getItems().add(value);
        }
    }

    private void updateTags() {
        for (Map.Entry<String, Label> e : cliTags.entrySet()) {
            boolean show = settings.hasCliOverride(e.getKey());
            e.getValue().setVisible(show);
            e.getValue().setManaged(show);
        }
    }

    private static String countInLabel(int bars) {
        return bars == 1 ? "1 bar" : bars + " bars";
    }

    private static String trimNumber(double value) {
        if (value == Math.rint(value)) return Integer.toString((int) Math.rint(value));
        return Double.toString(value);
    }

    // --- small UI factories -------------------------------------------------

    private static VBox card(String title) {
        VBox card = new VBox(6);
        card.getStyleClass().add("start-card");
        card.getChildren().add(label(title, "start-card-title"));
        return card;
    }

    private static HBox namedRow(String name, Node control, String cliKey) {
        Label l = label(name, "start-row-label");
        HBox row = new HBox(10, l, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label sectionLabel(String text) {
        Label l = label("// " + text, "hint-label");
        VBox.setMargin(l, new Insets(4, 0, 0, 0));
        return l;
    }

    private static Label label(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        return l;
    }

    private static Label todo(String text) {
        Label l = new Label("TODO: " + text);
        l.getStyleClass().add("todo-chip");
        l.setDisable(true);
        return l;
    }

    private static Button bracketButton(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("bracket-button");
        b.setOnAction(e -> action.run());
        return b;
    }

    private static CheckBox checkBox(String text, String key) {
        CheckBox c = new CheckBox(text);
        c.getStyleClass().add("start-check");
        c.setUserData(key);
        return c;
    }

    private static TextField numberField() {
        TextField f = new TextField();
        f.getStyleClass().add("number-field");
        f.setPrefWidth(64);
        return f;
    }

    private Label tagLabel(String key) {
        Label l = label("from CLI", "cli-tag");
        l.setVisible(false);
        l.setManaged(false);
        cliTags.put(key, l);
        return l;
    }
}
