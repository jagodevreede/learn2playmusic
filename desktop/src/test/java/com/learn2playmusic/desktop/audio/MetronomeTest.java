package com.learn2playmusic.desktop.audio;

import com.learn2playmusic.desktop.playback.PlaybackClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetronomeTest {

    @Test
    void schedulerThreadIsDaemonSoAMetronomeNeverBlocksJvmExit() {
        Thread thread = Metronome.schedulerThreadFactory().newThread(() -> { });
        assertTrue(thread.isDaemon());
        assertEquals("metronome", thread.getName());
    }

    @Test
    void stopBeforeStartIsSafeAndRepeatable() {
        Metronome metronome = new Metronome(120, Metronome.Sound.NONE, 0, new PlaybackClock());
        assertDoesNotThrow(metronome::stop);
        assertDoesNotThrow(metronome::stop);
    }
}
