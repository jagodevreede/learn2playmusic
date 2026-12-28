package com.learn2playmusic.desktop.audio;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SystemInputVolumeTest {

    @Test
    void parsesInputVolumeFromVolumeSettingsOutput() {
        OptionalInt parsed = SystemInputVolume.parsePercent(
                "output volume:39, input volume:64, alert volume:100, output muted:false");
        assertTrue(parsed.isPresent());
        assertEquals(64, parsed.getAsInt());
    }

    @Test
    void parsesSingleValueOutput() {
        assertEquals(1, SystemInputVolume.parsePercent("input volume:1").getAsInt());
        assertEquals(100, SystemInputVolume.parsePercent("input volume:100,").getAsInt());
    }

    @Test
    void missingOrGarbageOutputIsEmpty() {
        assertTrue(SystemInputVolume.parsePercent("").isPresent() == false);
        assertFalse(SystemInputVolume.parsePercent("output volume:39").isPresent());
        assertFalse(SystemInputVolume.parsePercent("volume settings unavailable").isPresent());
        assertFalse(SystemInputVolume.parsePercent(null).isPresent());
    }

    @Test
    void percentIsClampedToSliderRange() {
        assertEquals(0, SystemInputVolume.clampPercent(-5));
        assertEquals(0, SystemInputVolume.clampPercent(0));
        assertEquals(55, SystemInputVolume.clampPercent(55));
        assertEquals(100, SystemInputVolume.clampPercent(150));
        // Even a nonsensical reported value is clamped to the slider range.
        assertEquals(100, SystemInputVolume.parsePercent("input volume:250").getAsInt());
    }
}
