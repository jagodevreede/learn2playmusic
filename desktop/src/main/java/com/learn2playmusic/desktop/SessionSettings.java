package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

/**
 * All user-configurable session options, shared by the startup screen, the
 * in-session settings panel and the CLI.
 *
 * <p>Values are persisted as a plain {@link Properties} file under
 * {@code ~/.learn2playmusic/settings.properties}. CLI-provided values are
 * one-off overrides: they are applied on top of the saved file but are excluded
 * when saving, unless the user edits that field in the UI (which clears the
 * override marker).
 */
public final class SessionSettings {

    public enum Mode { GUIDED, FREE, FIRST_NOTE, TUNER }

    public enum TempoSource { AUTO, MANUAL }

    public enum Theme { LIGHT, DARK }

    // --- setting keys (also used as CLI option names) -----------------------
    public static final String KEY_SCORE = "score";
    public static final String KEY_MODE = "mode";
    public static final String KEY_START_MIC = "start-mic";
    public static final String KEY_START_CLICK = "start-click";
    public static final String KEY_TEMPO = "tempo";
    public static final String KEY_METRO_SOUND = "metro-sound";
    public static final String KEY_COUNT_IN = "count-in";
    public static final String KEY_DIFFICULTY = "difficulty";
    public static final String KEY_PITCH_CENTS = "pitch-cents";
    public static final String KEY_TIMING_MS = "timing-ms";
    public static final String KEY_MIC_DEVICE = "mic-device";
    public static final String KEY_REF_PITCH = "ref-pitch";
    public static final String KEY_THEME = "theme";
    public static final String KEY_ZOOM = "zoom";
    public static final String KEY_FEEDBACK = "feedback";
    public static final String KEY_REMEMBER = "remember";
    public static final String KEY_RECORD = "record";
    public static final String KEY_RECORD_DIR = "record-dir";
    public static final String KEY_MIC_GAIN = "mic-gain";
    public static final String KEY_TUNER_INSTRUMENT = "tuner-instrument";

    /** Software input gain range (dB) for the tuner mic-volume slider. */
    public static final double MIC_GAIN_MIN_DB = -24.0;
    public static final double MIC_GAIN_MAX_DB = 12.0;
    public static final double MIC_GAIN_DEFAULT_DB = 0.0;

    private static final int MAX_RECENT_SCORES = 5;

    // --- persisted fields ---------------------------------------------------
    private String scorePath;
    private final List<String> recentScores = new ArrayList<>();
    private Mode mode = Mode.GUIDED;
    private boolean startMic = true;
    private boolean startClick = false;
    private TempoSource tempoSource = TempoSource.AUTO;
    private double manualBpm = 120.0;
    private Metronome.Sound metronomeSound = Metronome.Sound.CLICK;
    private int countInBars = 2;
    private Difficulty difficulty = Difficulty.EASY;
    /** Displayed as a TODO placeholder today; kept in the model for later wiring. */
    private int pitchCents = 50;
    /** Displayed as a TODO placeholder today; kept in the model for later wiring. */
    private int timingMs = 30;
    /** Displayed as a TODO placeholder today; the mic currently uses the system default. */
    private String micDevice = "System default";
    private double referencePitchHz = 440.0;
    /** DARK is a TODO placeholder today. */
    private Theme theme = Theme.LIGHT;
    private boolean fitWidth = true;
    private int zoomPercent = 150;
    private boolean showFeedback = true;
    private boolean remember = true;
    private boolean record = false;
    /** Last folder used for recorded takes; empty means "ask again next session". */
    private String recordDir = "";
    /** Software gain trim in dB after capture (default 0 dB; set via --mic-gain). The tuner slider drives the macOS system input volume instead. */
    private double micGainDb = MIC_GAIN_DEFAULT_DB;
    /** Instrument whose written pitch the tuner displays (baritone sax by default). */
    private TransposingInstrument tunerInstrument = TransposingInstrument.DEFAULT;

    /** Keys currently overridden by CLI args (never written back to disk). */
    private final Set<String> cliOverrides = new LinkedHashSet<>();

    private SessionSettings() { }

    public static SessionSettings defaults() {
        return new SessionSettings();
    }

    /** Load saved settings; malformed values fall back to defaults individually. */
    public static SessionSettings load(Path path) {
        SessionSettings s = defaults();
        if (path == null || !Files.isRegularFile(path)) return s;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException ex) {
            System.err.println("Could not read settings file " + path + ": " + ex.getMessage());
            return s;
        }
        for (String name : p.stringPropertyNames()) {
            try {
                s.applyValue(name, p.getProperty(name));
            } catch (IllegalArgumentException ignored) {
                // Ignore stale/unknown keys from an older settings file.
            }
        }
        return s;
    }

    /** Save all non-CLI-overridden values to disk. */
    public void save(Path path) throws IOException {
        Properties p = new Properties();
        put(p, KEY_SCORE);
        p.setProperty("recent-scores", String.join("|", recentScores));
        put(p, KEY_MODE);
        p.setProperty(KEY_START_MIC, Boolean.toString(startMic));
        p.setProperty(KEY_START_CLICK, Boolean.toString(startClick));
        p.setProperty(KEY_TEMPO, tempoSource == TempoSource.AUTO
                ? "auto" : trimNumber(manualBpm));
        put(p, KEY_METRO_SOUND);
        p.setProperty(KEY_COUNT_IN, Integer.toString(countInBars));
        put(p, KEY_DIFFICULTY);
        p.setProperty(KEY_PITCH_CENTS, Integer.toString(pitchCents));
        p.setProperty(KEY_TIMING_MS, Integer.toString(timingMs));
        put(p, KEY_MIC_DEVICE);
        p.setProperty(KEY_REF_PITCH, trimNumber(referencePitchHz));
        put(p, KEY_THEME);
        put(p, KEY_TUNER_INSTRUMENT);
        p.setProperty(KEY_ZOOM, fitWidth ? "fit" : Integer.toString(zoomPercent));
        p.setProperty(KEY_FEEDBACK, Boolean.toString(showFeedback));
        p.setProperty(KEY_REMEMBER, Boolean.toString(remember));
        if (!hasCliOverride(KEY_RECORD)) {
            p.setProperty(KEY_RECORD, Boolean.toString(record));
        }
        if (!hasCliOverride(KEY_RECORD_DIR)) {
            p.setProperty(KEY_RECORD_DIR, recordDir);
        }
        if (!hasCliOverride(KEY_MIC_GAIN)) {
            p.setProperty(KEY_MIC_GAIN, trimNumber(micGainDb));
        }

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        try (OutputStream out = Files.newOutputStream(path)) {
            p.store(out, "Learn2Play Music - session settings");
        }
    }

    private void put(Properties p, String key) {
        if (hasCliOverride(key)) return;
        switch (key) {
            case KEY_SCORE -> { if (scorePath != null) p.setProperty(key, scorePath); }
            case KEY_MODE -> p.setProperty(key,
                    mode.name().replace('_', '-').toLowerCase(Locale.ROOT));
            case KEY_METRO_SOUND -> p.setProperty(key, metronomeSound.name());
            case KEY_DIFFICULTY -> p.setProperty(key, difficulty.name());
            case KEY_MIC_DEVICE -> p.setProperty(key, micDevice);
            case KEY_THEME -> p.setProperty(key, theme.name().toLowerCase(Locale.ROOT));
            case KEY_TUNER_INSTRUMENT -> p.setProperty(key, tunerInstrument.key());
            default -> { }
        }
    }

    private static String trimNumber(double value) {
        if (value == Math.rint(value)) return Integer.toString((int) Math.rint(value));
        return Double.toString(value);
    }

    /** Restore all built-in defaults in place (keeps references held by the UI valid). */
    public void resetToDefaults() {
        SessionSettings d = defaults();
        scorePath = d.scorePath;
        recentScores.clear();
        recentScores.addAll(d.recentScores);
        mode = d.mode;
        startMic = d.startMic;
        startClick = d.startClick;
        tempoSource = d.tempoSource;
        manualBpm = d.manualBpm;
        metronomeSound = d.metronomeSound;
        countInBars = d.countInBars;
        difficulty = d.difficulty;
        pitchCents = d.pitchCents;
        timingMs = d.timingMs;
        micDevice = d.micDevice;
        referencePitchHz = d.referencePitchHz;
        theme = d.theme;
        fitWidth = d.fitWidth;
        zoomPercent = d.zoomPercent;
        showFeedback = d.showFeedback;
        remember = d.remember;
        record = d.record;
        recordDir = d.recordDir;
        micGainDb = d.micGainDb;
        tunerInstrument = d.tunerInstrument;
        cliOverrides.clear();
    }

    /** Apply a single named value; throws for unknown/invalid values. */
    public void applyValue(String key, String raw) {
        if (raw == null) throw new IllegalArgumentException("Missing value for " + key);
        String value = raw.trim();
        switch (key) {
            case KEY_SCORE -> scorePath = value.isEmpty() ? null : value;
            case "recent-scores" -> {
                recentScores.clear();
                for (String part : value.split("\\|")) {
                    if (!part.isBlank()) recentScores.add(part.trim());
                }
                if (recentScores.size() > MAX_RECENT_SCORES) {
                    recentScores.subList(MAX_RECENT_SCORES, recentScores.size()).clear();
                }
            }
            case KEY_MODE -> mode = parseEnum(Mode.class, value);
            case KEY_START_MIC -> startMic = parseBoolean(value);
            case KEY_START_CLICK -> startClick = parseBoolean(value);
            case KEY_TEMPO -> {
                if (value.equalsIgnoreCase("auto")) {
                    tempoSource = TempoSource.AUTO;
                } else {
                    double bpm = parseDouble(value, 20, 300, "tempo");
                    tempoSource = TempoSource.MANUAL;
                    manualBpm = bpm;
                }
            }
            case KEY_METRO_SOUND -> metronomeSound = parseEnum(Metronome.Sound.class, value);
            case KEY_COUNT_IN -> {
                int bars = parseInt(value, 0, 4, "count-in");
                if (bars != 0 && bars != 1 && bars != 2 && bars != 4) {
                    throw new IllegalArgumentException("count-in must be 0, 1, 2 or 4 bars");
                }
                countInBars = bars;
            }
            case KEY_DIFFICULTY -> difficulty = parseEnum(Difficulty.class, value);
            case KEY_PITCH_CENTS -> pitchCents = parseInt(value, 1, 100, "pitch-cents");
            case KEY_TIMING_MS -> timingMs = parseInt(value, 1, 1000, "timing-ms");
            case KEY_MIC_DEVICE -> micDevice = value;
            case KEY_REF_PITCH -> referencePitchHz = parseDouble(value, 400, 500, "ref-pitch");
            case KEY_THEME -> theme = parseEnum(Theme.class, value);
            case KEY_ZOOM -> {
                if (value.equalsIgnoreCase("fit")) {
                    fitWidth = true;
                } else {
                    fitWidth = false;
                    zoomPercent = parseInt(value.replace("%", ""), 50, 300, "zoom");
                }
            }
            case KEY_FEEDBACK -> showFeedback = parseBoolean(value);
            case KEY_REMEMBER -> remember = parseBoolean(value);
            case KEY_RECORD -> record = parseBoolean(value);
            case KEY_RECORD_DIR -> recordDir = value;
            case KEY_MIC_GAIN -> micGainDb = parseDouble(value,
                    MIC_GAIN_MIN_DB, MIC_GAIN_MAX_DB, "mic-gain");
            case KEY_TUNER_INSTRUMENT ->
                    tunerInstrument = parseEnum(TransposingInstrument.class, value);
            default -> throw new IllegalArgumentException("Unknown setting: " + key);
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        String normalized = value.trim().replace('-', '_').replace(' ', '_')
                .toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(type, normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + type.getSimpleName() + ": " + value);
        }
    }

    private static boolean parseBoolean(String value) {
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("on")
                || value.equals("1")) return true;
        if (value.equalsIgnoreCase("false") || value.equalsIgnoreCase("off")
                || value.equals("0")) return false;
        throw new IllegalArgumentException("Expected true/false, got: " + value);
    }

    private static int parseInt(String value, int min, int max, String name) {
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + name + ": " + value);
        }
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
        }
        return parsed;
    }

    private static double parseDouble(String value, double min, double max, String name) {
        double parsed;
        try {
            parsed = Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + name + ": " + value);
        }
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
        }
        return parsed;
    }

    /** Remember the chosen score and add it to the front of the recent list. */
    public void rememberScore(String path) {
        scorePath = path;
        recentScores.remove(path);
        recentScores.add(0, path);
        if (recentScores.size() > MAX_RECENT_SCORES) {
            recentScores.subList(MAX_RECENT_SCORES, recentScores.size()).clear();
        }
    }

    public boolean hasCliOverride(String key) {
        return cliOverrides.contains(key);
    }

    public boolean hasAnyCliOverride() {
        return !cliOverrides.isEmpty();
    }

    public void markCliOverride(String key) {
        cliOverrides.add(key);
    }

    /** Called when the user edits a CLI-controlled field in the UI. */
    public void clearCliOverride(String key) {
        cliOverrides.remove(key);
    }

    /** Default location of the persisted settings file. */
    public static Path defaultPath() {
        return Path.of(System.getProperty("user.home"), ".learn2playmusic", "settings.properties");
    }

    // --- accessors ----------------------------------------------------------
    public String getScorePath() { return scorePath; }
    public void setScorePath(String scorePath) { this.scorePath = scorePath; }
    public List<String> getRecentScores() { return recentScores; }
    public Mode getMode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }
    public boolean isStartMic() { return startMic; }
    public void setStartMic(boolean startMic) { this.startMic = startMic; }
    public boolean isStartClick() { return startClick; }
    public void setStartClick(boolean startClick) { this.startClick = startClick; }
    public TempoSource getTempoSource() { return tempoSource; }
    public double getManualBpm() { return manualBpm; }
    public void setManualBpm(double manualBpm) { this.manualBpm = manualBpm; }
    public Metronome.Sound getMetronomeSound() { return metronomeSound; }
    public int getCountInBars() { return countInBars; }
    /** Count-in is meaningless when the score starts on the player's first note. */
    public boolean isCountInAvailable() { return mode != Mode.FIRST_NOTE; }
    /** Effective count-in for the active mode; the saved value is left untouched. */
    public int effectiveCountInBars() { return isCountInAvailable() ? countInBars : 0; }
    public Difficulty getDifficulty() { return difficulty; }
    public int getPitchCents() { return pitchCents; }
    public int getTimingMs() { return timingMs; }
    public String getMicDevice() { return micDevice; }
    public double getReferencePitchHz() { return referencePitchHz; }
    public Theme getTheme() { return theme; }
    public boolean isFitWidth() { return fitWidth; }
    public int getZoomPercent() { return zoomPercent; }
    public boolean isShowFeedback() { return showFeedback; }
    public void setShowFeedback(boolean showFeedback) { this.showFeedback = showFeedback; }
    public boolean isRemember() { return remember; }
    public void setRemember(boolean remember) { this.remember = remember; }
    public boolean isRecord() { return record; }
    public void setRecord(boolean record) { this.record = record; }
    public String getRecordDir() { return recordDir; }
    public void setRecordDir(String recordDir) { this.recordDir = recordDir; }
    public double getMicGainDb() { return micGainDb; }
    public void setMicGainDb(double micGainDb) { this.micGainDb = micGainDb; }
    public TransposingInstrument getTunerInstrument() { return tunerInstrument; }
    public void setTunerInstrument(TransposingInstrument tunerInstrument) { this.tunerInstrument = tunerInstrument; }
}
