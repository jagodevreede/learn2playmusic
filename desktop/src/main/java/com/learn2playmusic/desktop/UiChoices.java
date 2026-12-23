package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;
import javafx.util.StringConverter;

import java.util.List;
import java.util.Locale;

/** Shared option labels and converters used by the setup and practice controls. */
final class UiChoices {

    static final String AUTO_TEMPO = "Auto (from score)";
    static final List<String> TEMPO_PRESETS = List.of(
            "60", "70", "80", "90", "100", "110", "120", "140", "160", "180", "200");

    private UiChoices() { }

    static StringConverter<Metronome.Sound> metronomeSoundConverter() {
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

    static String difficultyLabel(Difficulty difficulty) {
        if (difficulty == null) return "";
        String name = difficulty.name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static StringConverter<Difficulty> difficultyConverter() {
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
