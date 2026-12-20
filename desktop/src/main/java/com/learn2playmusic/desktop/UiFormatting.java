package com.learn2playmusic.desktop;

/** Small formatters shared by settings persistence and the UI. */
final class UiFormatting {

    private UiFormatting() { }

    static String trimNumber(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        return Double.toString(value);
    }
}
