package com.learn2playmusic.desktop.settings;

import com.learn2playmusic.desktop.Main;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses command-line arguments into {@link SessionSettings} overrides.
 *
 * <p>Overrides are one-off: they are applied on top of the saved settings for
 * this launch only and are excluded when settings are written back to disk.
 */
public final class CliOptions {

    private static final Set<String> VALUE_KEYS = Set.of(
            SessionSettings.KEY_SCORE, SessionSettings.KEY_MODE, SessionSettings.KEY_TEMPO,
            SessionSettings.KEY_METRO_SOUND, SessionSettings.KEY_COUNT_IN,
            SessionSettings.KEY_DIFFICULTY, SessionSettings.KEY_PITCH_CENTS,
            SessionSettings.KEY_TIMING_MS, SessionSettings.KEY_MIC_DEVICE,
            SessionSettings.KEY_REF_PITCH, SessionSettings.KEY_THEME, SessionSettings.KEY_ZOOM,
            SessionSettings.KEY_MIC_GAIN,
            SessionSettings.KEY_NOTE_CUTOFF,
            SessionSettings.KEY_NOTE_START_MS,
            SessionSettings.KEY_TUNER_INSTRUMENT);

    private static final Set<String> BOOLEAN_KEYS = Set.of(
            SessionSettings.KEY_START_CLICK, SessionSettings.KEY_PLAY_CLICK,
            SessionSettings.KEY_FEEDBACK, SessionSettings.KEY_REMEMBER);

    public boolean help;
    public boolean autoStart;
    public boolean resetSettings;
    public boolean noSave;
    public Path settingsFile;
    /** Setting key -> raw CLI value, in argument order. */
    public final Map<String, String> overrides = new LinkedHashMap<>();
    public final List<String> errors = new ArrayList<>();

    public static CliOptions parse(String[] args) {
        CliOptions cli = new CliOptions();
        if (args == null) return cli;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i].trim();
            if (arg.isEmpty()) continue;

            if (arg.equals("--help") || arg.equals("-h")) {
                cli.help = true;
            } else if (arg.equals("--autostart") || arg.equals("-A")) {
                cli.autoStart = true;
            } else if (arg.equals("--reset-settings")) {
                cli.resetSettings = true;
            } else if (arg.equals("--no-save")) {
                cli.noSave = true;
            } else if (arg.equals("--settings-file")) {
                if (i + 1 >= args.length || args[i + 1].startsWith("--")) {
                    cli.errors.add("--settings-file needs a path");
                } else {
                    cli.setSettingsFile(args[++i]);
                }
            } else if (arg.startsWith("--settings-file=")) {
                cli.setSettingsFile(arg.substring("--settings-file=".length()));
            } else if (arg.startsWith("--")) {
                i += cli.parseSetting(arg.substring(2), args, i);
            } else if (arg.startsWith("-")) {
                cli.errors.add("Unknown option: " + arg);
            } else if (cli.overrides.containsKey(SessionSettings.KEY_SCORE)) {
                cli.errors.add("Unexpected argument: " + arg);
            } else {
                // Legacy positional form: the score file.
                cli.overrides.put(SessionSettings.KEY_SCORE, arg);
            }
        }
        return cli;
    }

    /** Returns the number of following argument tokens consumed. */
    private int parseSetting(String option, String[] args, int index) {
        String name = option;
        String inlineValue = null;
        int eq = option.indexOf('=');
        if (eq >= 0) {
            name = option.substring(0, eq);
            inlineValue = option.substring(eq + 1);
        }

        if (VALUE_KEYS.contains(name)) {
            String value = inlineValue;
            if (value == null) {
                if (index + 1 >= args.length || args[index + 1].startsWith("--")) {
                    errors.add("--" + name + " needs a value");
                    return 0;
                }
                value = args[index + 1];
            }
            recordOverride(name, value);
            return inlineValue == null ? 1 : 0;
        } else if (BOOLEAN_KEYS.contains(name)) {
            String value = "true";
            if (inlineValue != null) {
                value = inlineValue;
            } else if (index + 1 < args.length
                    && (args[index + 1].equalsIgnoreCase("true")
                    || args[index + 1].equalsIgnoreCase("false"))) {
                value = args[index + 1];
                recordOverride(name, value);
                return 1;
            }
            recordOverride(name, value);
            return 0;
        } else {
            errors.add("Unknown option: --" + name);
            return 0;
        }
    }

    private void setSettingsFile(String value) {
        if (value.isBlank()) {
            errors.add("--settings-file needs a path");
            return;
        }
        try {
            settingsFile = Path.of(value);
        } catch (InvalidPathException ex) {
            errors.add("--settings-file: " + ex.getMessage());
        }
    }

    private void recordOverride(String name, String value) {
        try {
            SessionSettings.defaults().applyValue(name, value);
        } catch (IllegalArgumentException ex) {
            errors.add("--" + name + ": " + ex.getMessage());
            return;
        }
        overrides.put(name, value);
    }

    /** Apply validated overrides on top of the given settings. */
    public void applyTo(SessionSettings settings) {
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            settings.applyValue(entry.getKey(), entry.getValue());
            settings.markCliOverride(entry.getKey());
        }
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public String usage() {
        return """
                Learn2Play Music - session setup
                Usage: mvn -q exec:java -pl desktop \\
                  -Dexec.mainClass=com.learn2playmusic.desktop.Main \\
                  -Dexec.args="[options] [score.mxl]"

                Score & mode
                  --score <file>            MusicXML score to load (also accepted as first positional arg)
                  --mode guided|free|first-note|tuner  Session mode (default: guided)
                  --start-click[=false]     Start the click track with the session (default: false)
                  --feedback[=false]        Colour notes green/red while playing (default: true)

                Tempo & click
                  --tempo auto|<bpm>        Auto from score, or manual tempo 20-300
                  --metro-sound CLICK|KICK|RIMSHOT|WOODBLOCK|COWBELL|NONE
                  --play-click[=false]      Click during play; count-in stays audible (default: true)
                  --count-in 0|1|2|4       Count-in bars (default: 2)

                Judging & audio
                  --difficulty easy|medium|hard
                  --pitch-cents <n>         Pitch window (placeholder until scoring is wired)
                  --timing-ms <n>           Timing window (placeholder until scoring is wired)
                  --mic-device <name>       Input device (placeholder until device selection is wired)
                  --mic-gain <dB>           Software gain trim after capture, -24..+12 dB (default: 0)
                  --note-cutoff <dBFS>      Minimum post-gain peak level for notes, -48..0 (default: -30)
                  --note-start-ms <n>       Minimum stable pitch before a note counts, 20-250 (default: 50)
                  --ref-pitch <hz>          Tuner reference pitch 400-500 (default: 440)
                  --tuner-instrument <name> Written pitch on tuner: baritone-sax (default), alto-sax,
                                            tenor-sax, soprano-sax, clarinet, trumpet, horn, concert

                Appearance & persistence
                  --theme light|dark        Sheet theme (dark is a TODO placeholder)
                  --zoom fit|<percent>      Zoom, 50-300 (default: fit)
                  --remember[=false]        Save settings for next launch (default: true)
                  --no-save                 Never write settings this launch
                  --reset-settings          Ignore saved settings, use built-in defaults
                  --settings-file <path>    Override the settings file location
                  --autostart, -A           Start the session immediately
                  --help, -h                Show this help
                """;
    }
}
