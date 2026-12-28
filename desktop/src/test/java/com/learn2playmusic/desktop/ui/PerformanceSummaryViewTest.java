package com.learn2playmusic.desktop.ui;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PerformanceSummaryViewTest {

    private static int channel(double value) {
        return (int) Math.round(value * 255.0);
    }

    private static String rgb(Color color) {
        return String.format("#%02X%02X%02X",
                channel(color.getRed()), channel(color.getGreen()), channel(color.getBlue()));
    }

    @Test
    void scoreColorRunsFromRedAtZeroToGreenAtHundred() {
        assertEquals("#EF6B6B", rgb(PerformanceSummaryView.scoreColor(0)));
        assertEquals("#A9E6C4", rgb(PerformanceSummaryView.scoreColor(100)));
        assertEquals("#EF6B6B", rgb(PerformanceSummaryView.scoreColor(-20)),
                "negative percentages clamp to the low color");
        assertEquals("#A9E6C4", rgb(PerformanceSummaryView.scoreColor(120)),
                "percentages above 100 clamp to the high color");
    }

    @Test
    void scoreColorMovesThroughWarmHuesAsItImproves() {
        double previousHue = -1.0;
        for (int percent = 0; percent <= 100; percent += 25) {
            double hue = PerformanceSummaryView.scoreColor(percent).getHue();
            assertTrue(hue > previousHue, "hue should advance from red toward green");
            previousHue = hue;
        }
    }
}
