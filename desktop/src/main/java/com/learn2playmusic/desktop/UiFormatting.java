package com.learn2playmusic.desktop;

/** Small formatters shared by settings persistence and the UI. */
final class UiFormatting {

    private UiFormatting() { }

    static String trimNumber(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        return Double.toString(value);
    }

    private static final String[] NOTE_NAMES = {
            "C", "C\u266F/D\u266D", "D", "D\u266F/E\u266D", "E", "F",
            "F\u266F/G\u266D", "G", "G\u266F/A\u266D", "A", "A\u266F/B\u266D", "B"
    };

    /** Written note label with octave, e.g. {@code C4} or {@code B♭2} (written MIDI). */
    static String writtenNoteLabel(int writtenMidi) {
        int pc = Math.floorMod(writtenMidi, 12);
        int octave = Math.floorDiv(writtenMidi, 12) - 1;
        return NOTE_NAMES[pc] + octave;
    }
}
