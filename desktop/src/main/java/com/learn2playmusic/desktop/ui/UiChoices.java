package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.desktop.audio.Metronome;
import com.learn2playmusic.desktop.settings.SessionSettings;
import com.learn2playmusic.desktop.util.UiFormatting;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.util.StringConverter;

/** Shared option labels and converters used by the menu and practice controls. */
public final class UiChoices {

    public static final String AUTO_TEMPO = "Auto (from score)";
    public static final List<String> TEMPO_PRESETS = List.of(
            "60", "70", "80", "90", "100", "110", "120", "140", "160", "180", "200");
    public static final List<Integer> COUNT_IN_OPTIONS = List.of(0, 1, 2, 4);
    /** Audible sounds shown in pickers; click muting is the separate Play click toggle. */
    public static final List<Metronome.Sound> CLICK_SOUNDS = List.of(
            Metronome.Sound.CLICK, Metronome.Sound.KICK, Metronome.Sound.RIMSHOT,
            Metronome.Sound.WOODBLOCK, Metronome.Sound.COWBELL);

    private UiChoices() { }

    public static List<String> tempoOptions(SessionSettings settings) {
        List<String> options = new ArrayList<>();
        options.add(AUTO_TEMPO);
        options.addAll(TEMPO_PRESETS);
        String manual = UiFormatting.trimNumber(settings.getManualBpm());
        if (!options.contains(manual)) {
            options.add(manual);
        }
        return options;
    }

    public static String tempoLabel(String value) {
        return AUTO_TEMPO.equals(value) ? "Auto (from score)" : value + " BPM";
    }

    public static String soundLabel(Metronome.Sound sound) {
        if (sound == null) return "";
        String name = sound.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public static String countInLabel(int bars) {
        return bars == 1 ? "1 bar" : bars + " bars";
    }

    public static StringConverter<Metronome.Sound> metronomeSoundConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(Metronome.Sound sound) {
                return sound == null ? "" : sound.name();
            }

            @Override
            public Metronome.Sound fromString(String value) {
                return Metronome.Sound.valueOf(value);
            }
        };
    }

    public static String difficultyLabel(Difficulty difficulty) {
        if (difficulty == null) return "";
        String name = difficulty.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public static StringConverter<Difficulty> difficultyConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(Difficulty difficulty) {
                return difficultyLabel(difficulty);
            }

            @Override
            public Difficulty fromString(String value) {
                return Difficulty.valueOf(value.toUpperCase(Locale.ROOT));
            }
        };
    }
}
