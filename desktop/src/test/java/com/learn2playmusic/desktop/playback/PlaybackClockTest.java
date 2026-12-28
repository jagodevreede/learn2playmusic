package com.learn2playmusic.desktop.playback;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaybackClockTest {

    @Test
    void triggerStampWinsOverTheMetronomesFirstTick() {
        PlaybackClock clock = new PlaybackClock();
        clock.configure(120, 0);
        assertFalse(clock.isRunning());

        clock.markBeatOneIfUnset(1_000L);
        clock.markBeatOneIfUnset(2_000L);  // metronome beat 1 must not overwrite
        assertEquals(1_000L, clock.expectedTimeNs(0, 1));
        assertTrue(clock.isRunning());

        // A fresh run clears the stamp again.
        clock.configure(120, 0);
        assertFalse(clock.isRunning());
        clock.markBeatOneIfUnset(5_000L);
        assertEquals(5_000L, clock.expectedTimeNs(0, 1));
    }
}
