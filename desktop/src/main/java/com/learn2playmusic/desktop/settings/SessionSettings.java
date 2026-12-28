package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.core.exercise.PrimaVistaRange;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.audio.Metronome;
import com.learn2playmusic.desktop.util.UiFormatting;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * All user-configurable session options, shared by the menus, practice UI
 * and the CLI.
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
    /** Built-in generated exercise id (e.g. {@code scales/c-major}), or null for a custom score. */
    public static final String KEY_EXERCISE = "exercise";
    /** Furthest progress per generated exercise id, stored as whole percentages. */
    public static final String KEY_EXERCISE_PROGRESS = "exercise-progress";
    public static final String KEY_MODE = "mode";
    public static final String KEY_START_CLICK = "start-click";
    public static final String KEY_TEMPO = "tempo";
    public static final String KEY_METRO_SOUND = "metro-sound";
    public static final String KEY_PLAY_CLICK = "play-click";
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
    public static final String KEY_MIC_GAIN = "mic-gain";
    public static final String KEY_NOTE_CUTOFF = "note-cutoff";
    public static final String KEY_NOTE_START_MS = "note-start-ms";
    public static final String KEY_TUNER_INSTRUMENT = "tuner-instrument";
    public static final String KEY_PRIMA_VISTA_LOW = "prima-vista-low";
    public static final String KEY_PRIMA_VISTA_HIGH = "prima-vista-high";

    /** Software input gain range (dB) for the tuner mic-volume slider. */
    public static final double MIC_GAIN_MIN_DB = -24.0;
    public static final double MIC_GAIN_MAX_DB = 12.0;
    public static final double MIC_GAIN_DEFAULT_DB = 0.0;

    /** Post-gain peak-level range for the minimum note cutoff (dBFS). */
    public static final double NOTE_CUTOFF_MIN_DB = -48.0;
    public static final double NOTE_CUTOFF_MAX_DB = 0.0;
    public static final double NOTE_CUTOFF_DEFAULT_DB = -30.0;

    /** Range for the minimum stable-pitch duration before a note counts (ms). */
    public static final int NOTE_START_MIN_MS = 20;
    public static final int NOTE_START_MAX_MS = 250;
    public static final int NOTE_START_DEFAULT_MS = 50;

    private static final int MAX_RECENT_SCORES = 5;
    /**
     * Version 3 stores Prima Vista progress as % of the 420-point total maximum
     * (320 note points + 100-point time bonus, not measures or note-only score).
     */
    private static final String KEY_PROGRESS_VERSION = "progress-version";
    private static final String CURRENT_PROGRESS_VERSION = "3";

    // --- persisted fields ---------------------------------------------------
    private String scorePath;
    private String exerciseId;
    private final Map<String, Integer> exerciseProgress = new LinkedHashMap<>();
    private final List<String> recentScores = new ArrayList<>();
    private Mode mode = Mode.GUIDED;
    private boolean startClick = false;
    private TempoSource tempoSource = TempoSource.AUTO;
    private double manualBpm = 120.0;
    /** Preferred audible click variant; muting is controlled separately by playClick. */
    private Metronome.Sound metronomeSound = Metronome.Sound.CLICK;
    /** Whether normal beats are audible during play; count-in clicks stay audible. */
    private boolean playClick = true;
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
    /** Software gain trim in dB after capture (default 0 dB; set via --mic-gain). The tuner slider drives the macOS system input volume instead. */
    private double micGainDb = MIC_GAIN_DEFAULT_DB;
    /** Minimum post-gain peak level (dBFS) for a mic pitch frame to count as a note. */
    private double noteCutoffDb = NOTE_CUTOFF_DEFAULT_DB;
    /** Minimum stable-pitch time before a detected pitch counts as a note. */
    private int noteStartMs = NOTE_START_DEFAULT_MS;
    /** Instrument whose written pitch the tuner displays (baritone sax by default). */
    private TransposingInstrument tunerInstrument = TransposingInstrument.DEFAULT;
    /** Written MIDI range for Prima Vista; null means the instrument's full range. */
    private Integer primaVistaLowMidi;
    private Integer primaVistaHighMidi;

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
            if (name.equals(KEY_PROGRESS_VERSION)) continue;
            try {
                s.applyValue(name, p.getProperty(name));
            } catch (IllegalArgumentException ignored) {
                // Ignore stale/unknown keys from an older settings file.
            }
        }
        // Older builds saved Prima Vista progress as completed measures, then
        // as % of the note-only 320-point maximum. Neither is comparable to
        // the 420-point total (including the time bonus), so migrate once by
        // clearing only Prima Vista's old progress entries.
        if (!CURRENT_PROGRESS_VERSION.equals(p.getProperty(KEY_PROGRESS_VERSION))) {
            s.exerciseProgress.keySet().removeIf(id -> id.startsWith("prima-vista/"));
        }
        // Explicit play-click wins over legacy metro-sound=NONE regardless of file order.
        if (p.containsKey(KEY_PLAY_CLICK)) {
            try {
                s.playClick = parseBoolean(p.getProperty(KEY_PLAY_CLICK));
            } catch (IllegalArgumentException ignored) {
                // Keep the value applied by the loop (default true or legacy NONE -> false).
            }
        }
        return s;
    }

    /** Save all non-CLI-overridden values to disk. */
    public void save(Path path) throws IOException {
        Properties p = new Properties();
        put(p, KEY_SCORE, scorePath);
        put(p, KEY_EXERCISE, exerciseId);
        put(p, KEY_EXERCISE_PROGRESS, exerciseProgress.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("|")));
        p.setProperty(KEY_PROGRESS_VERSION, CURRENT_PROGRESS_VERSION);
        p.setProperty("recent-scores", String.join("|", recentScores));
        put(p, KEY_MODE, mode.name().replace('_', '-').toLowerCase(Locale.ROOT));
        put(p, KEY_START_CLICK, Boolean.toString(startClick));
        put(p, KEY_TEMPO, tempoSource == TempoSource.AUTO
                ? "auto" : UiFormatting.trimNumber(manualBpm));
        put(p, KEY_METRO_SOUND, metronomeSound.name());
        put(p, KEY_PLAY_CLICK, Boolean.toString(playClick));
        put(p, KEY_COUNT_IN, Integer.toString(countInBars));
        put(p, KEY_DIFFICULTY, difficulty.name());
        put(p, KEY_PITCH_CENTS, Integer.toString(pitchCents));
        put(p, KEY_TIMING_MS, Integer.toString(timingMs));
        put(p, KEY_MIC_DEVICE, micDevice);
        put(p, KEY_REF_PITCH, UiFormatting.trimNumber(referencePitchHz));
        put(p, KEY_THEME, theme.name().toLowerCase(Locale.ROOT));
        put(p, KEY_TUNER_INSTRUMENT, tunerInstrument.key());
        put(p, KEY_ZOOM, fitWidth ? "fit" : Integer.toString(zoomPercent));
        put(p, KEY_FEEDBACK, Boolean.toString(showFeedback));
        put(p, KEY_REMEMBER, Boolean.toString(remember));
        put(p, KEY_MIC_GAIN, UiFormatting.trimNumber(micGainDb));
        put(p, KEY_NOTE_CUTOFF, UiFormatting.trimNumber(noteCutoffDb));
        put(p, KEY_NOTE_START_MS, Integer.toString(noteStartMs));
        if (primaVistaLowMidi != null) {
            put(p, KEY_PRIMA_VISTA_LOW, Integer.toString(primaVistaLowMidi));
        }
        if (primaVistaHighMidi != null) {
            put(p, KEY_PRIMA_VISTA_HIGH, Integer.toString(primaVistaHighMidi));
        }

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        try (OutputStream out = Files.newOutputStream(path)) {
            p.store(out, "Learn2Play Music - session settings");
        }
    }

    private void put(Properties p, String key, String value) {
        if (value == null || hasCliOverride(key)) return;
        p.setProperty(key, value);
    }

    /** Restore all built-in defaults in place (keeps references held by the UI valid). */
    public void resetToDefaults() {
        copyValuesFrom(defaults());
        cliOverrides.clear();
    }

    private void copyValuesFrom(SessionSettings source) {
        scorePath = source.scorePath;
        exerciseId = source.exerciseId;
        exerciseProgress.clear();
        exerciseProgress.putAll(source.exerciseProgress);
        recentScores.clear();
        recentScores.addAll(source.recentScores);
        mode = source.mode;
        startClick = source.startClick;
        tempoSource = source.tempoSource;
        manualBpm = source.manualBpm;
        metronomeSound = source.metronomeSound;
        playClick = source.playClick;
        countInBars = source.countInBars;
        difficulty = source.difficulty;
        pitchCents = source.pitchCents;
        timingMs = source.timingMs;
        micDevice = source.micDevice;
        referencePitchHz = source.referencePitchHz;
        theme = source.theme;
        fitWidth = source.fitWidth;
        zoomPercent = source.zoomPercent;
        showFeedback = source.showFeedback;
        remember = source.remember;
        micGainDb = source.micGainDb;
        noteCutoffDb = source.noteCutoffDb;
        noteStartMs = source.noteStartMs;
        tunerInstrument = source.tunerInstrument;
        primaVistaLowMidi = source.primaVistaLowMidi;
        primaVistaHighMidi = source.primaVistaHighMidi;
    }

    /** Apply a single named value; throws for unknown/invalid values. */
    public void applyValue(String key, String raw) {
        if (raw == null) throw new IllegalArgumentException("Missing value for " + key);
        String value = raw.trim();
        switch (key) {
            case KEY_SCORE -> scorePath = value.isEmpty() ? null : value;
            case KEY_EXERCISE -> exerciseId = value.isEmpty() ? null : value;
            case KEY_EXERCISE_PROGRESS -> parseExerciseProgress(value);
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
            case KEY_METRO_SOUND -> {
                Metronome.Sound sound = parseEnum(Metronome.Sound.class, value);
                if (sound == Metronome.Sound.NONE) {
                    // Legacy/CLI way to mute; keep the preferred sound for toggling back on.
                    playClick = false;
                } else {
                    metronomeSound = sound;
                }
            }
            case KEY_PLAY_CLICK -> playClick = parseBoolean(value);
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
            case KEY_MIC_GAIN -> micGainDb = parseDouble(value,
                    MIC_GAIN_MIN_DB, MIC_GAIN_MAX_DB, "mic-gain");
            case KEY_NOTE_CUTOFF -> noteCutoffDb = parseDouble(value,
                    NOTE_CUTOFF_MIN_DB, NOTE_CUTOFF_MAX_DB, "note-cutoff");
            case KEY_NOTE_START_MS -> noteStartMs = parseInt(value,
                    NOTE_START_MIN_MS, NOTE_START_MAX_MS, "note-start-ms");
            case KEY_TUNER_INSTRUMENT ->
                    tunerInstrument = parseEnum(TransposingInstrument.class, value);
            case KEY_PRIMA_VISTA_LOW ->
                    primaVistaLowMidi = parseInt(value, 0, 127, "prima-vista-low");
            case KEY_PRIMA_VISTA_HIGH ->
                    primaVistaHighMidi = parseInt(value, 0, 127, "prima-vista-high");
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

    private void parseExerciseProgress(String value) {
        exerciseProgress.clear();
        if (value == null || value.isBlank()) return;
        for (String token : value.split("\\|")) {
            int eq = token.indexOf('=');
            if (eq <= 0 || eq == token.length() - 1) continue;
            String id = token.substring(0, eq).trim();
            try {
                int percent = Integer.parseInt(token.substring(eq + 1).trim());
                if (!id.isEmpty() && percent >= 0 && percent <= 100) {
                    exerciseProgress.put(id, percent);
                }
            } catch (NumberFormatException ignored) {
                // Ignore one bad entry instead of losing all stored progress.
            }
        }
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
        if (!Double.isFinite(parsed) || parsed < min || parsed > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max);
        }
        return parsed;
    }

    /** Remember the chosen custom score and add it to the front of the recent list. */
    public void rememberScore(String path) {
        chooseScorePath(path);
        recentScores.remove(path);
        recentScores.add(0, path);
        if (recentScores.size() > MAX_RECENT_SCORES) {
            recentScores.subList(MAX_RECENT_SCORES, recentScores.size()).clear();
        }
    }

    /** Choose a custom/recent score; it is no longer a generated exercise. */
    public void chooseScorePath(String path) {
        scorePath = path;
        exerciseId = null;
    }

    /** Select a generated exercise without adding its cache file to the recent list. */
    public void selectExercise(String exerciseId, String generatedPath) {
        if (exerciseId == null || exerciseId.isBlank()) {
            throw new IllegalArgumentException("Exercise id is required");
        }
        this.exerciseId = exerciseId;
        this.scorePath = generatedPath;
    }

    public void clearExerciseSelection() {
        exerciseId = null;
    }

    public String getExerciseId() {
        return exerciseId;
    }

    /** Furthest progress (0..100) reached in a generated exercise. */
    public int getExerciseProgressPercent(String exerciseId) {
        if (exerciseId == null) return 0;
        return exerciseProgress.getOrDefault(exerciseId, 0);
    }

    public double getExerciseProgress(String exerciseId) {
        return getExerciseProgressPercent(exerciseId) / 100.0;
    }

    /**
     * Record how far a play-through got. Progress only moves forward and is
     * kept as a whole percentage, so the library bars stay stable.
     *
     * @return true when the stored best progress increased
     */
    public boolean recordExerciseProgress(String exerciseId, double fraction) {
        if (exerciseId == null || exerciseId.isBlank() || !Double.isFinite(fraction)) return false;
        int percent = (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * 100.0);
        int previous = exerciseProgress.getOrDefault(exerciseId, 0);
        if (percent <= previous) return false;
        exerciseProgress.put(exerciseId, percent);
        return true;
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
    public boolean isStartClick() { return startClick; }
    public TempoSource getTempoSource() { return tempoSource; }
    public double getManualBpm() { return manualBpm; }
    public Metronome.Sound getMetronomeSound() { return metronomeSound; }
    public boolean isPlayClick() { return playClick; }
    public int getCountInBars() { return countInBars; }
    /** Count-in is always available; first-note runs trigger it on demand. */
    public boolean isCountInAvailable() { return true; }
    /** Effective count-in bars used when a count-in is requested. */
    public int effectiveCountInBars() { return countInBars; }
    public Difficulty getDifficulty() { return difficulty; }
    public int getPitchCents() { return pitchCents; }
    public int getTimingMs() { return timingMs; }
    public String getMicDevice() { return micDevice; }
    public double getReferencePitchHz() { return referencePitchHz; }
    public Theme getTheme() { return theme; }
    public boolean isFitWidth() { return fitWidth; }
    public int getZoomPercent() { return zoomPercent; }
    public boolean isShowFeedback() { return showFeedback; }
    public boolean isRemember() { return remember; }
    public double getMicGainDb() { return micGainDb; }
    public double getNoteCutoffDb() { return noteCutoffDb; }
    public void setNoteCutoffDb(double db) { noteCutoffDb = clampNoteCutoffDb(db); }
    public int getNoteStartMs() { return noteStartMs; }
    public void setNoteStartMs(int ms) { noteStartMs = clampNoteStartMs(ms); }

    /** Clamp a cutoff value into the supported dBFS range; non-finite falls back to the default. */
    public static double clampNoteCutoffDb(double db) {
        if (!Double.isFinite(db)) return NOTE_CUTOFF_DEFAULT_DB;
        return Math.max(NOTE_CUTOFF_MIN_DB, Math.min(NOTE_CUTOFF_MAX_DB, db));
    }

    /** Clamp a note-start duration into the supported millisecond range. */
    public static int clampNoteStartMs(int ms) {
        return Math.max(NOTE_START_MIN_MS, Math.min(NOTE_START_MAX_MS, ms));
    }

    public TransposingInstrument getTunerInstrument() { return tunerInstrument; }

    /** Effective Prima Vista written range, clamped to the selected instrument. */
    public PrimaVistaRange getPrimaVistaRange(TransposingInstrument instrument) {
        TransposingInstrument selected = instrument != null
                ? instrument : TransposingInstrument.DEFAULT;
        int boundsLow = selected.lowestPlayableWrittenMidi();
        int boundsHigh = selected.highestPlayableWrittenMidi();
        int requestedLow = primaVistaLowMidi != null ? primaVistaLowMidi : boundsLow;
        int requestedHigh = primaVistaHighMidi != null ? primaVistaHighMidi : boundsHigh;
        if (boundsHigh - boundsLow < PrimaVistaRange.MIN_SPAN_SEMITONES) {
            return new PrimaVistaRange(boundsLow, boundsLow + PrimaVistaRange.MIN_SPAN_SEMITONES);
        }
        return PrimaVistaRange.clamp(requestedLow, requestedHigh, boundsLow, boundsHigh);
    }

    public void setPrimaVistaRange(int lowMidi, int highMidi) {
        PrimaVistaRange range = new PrimaVistaRange(lowMidi, highMidi);
        primaVistaLowMidi = range.lowMidi();
        primaVistaHighMidi = range.highMidi();
    }
}
