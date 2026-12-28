package com.learn2playmusic.desktop.util;


/** Small formatters shared by settings persistence and the UI. */
public final class UiFormatting {

    private UiFormatting() { }

    public static String trimNumber(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        return Double.toString(value);
    }

    private static final String[] NOTE_NAMES = {
            "C", "C\u266F/D\u266D", "D", "D\u266F/E\u266D", "E", "F",
            "F\u266F/G\u266D", "G", "G\u266F/A\u266D", "A", "A\u266F/B\u266D", "B"
    };

    /** Written note label with octave, e.g. {@code C4} or {@code B♭2} (written MIDI). */
    public static String writtenNoteLabel(int writtenMidi) {
        int pc = Math.floorMod(writtenMidi, 12);
        int octave = Math.floorDiv(writtenMidi, 12) - 1;
        return NOTE_NAMES[pc] + octave;
    }
}
