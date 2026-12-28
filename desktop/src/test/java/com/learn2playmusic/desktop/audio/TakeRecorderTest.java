package com.learn2playmusic.desktop.audio;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TakeRecorderTest {

    /** Mic stand-in that records the staged WAV path without opening an audio device. */
    private static final class FakeMic extends MicInput {
        private Path wav;

        @Override
        public synchronized void startRecording(Path wavFile) {
            wav = wavFile;
        }

        @Override
        public synchronized Path stopRecording() {
            return wav;
        }
    }

    @Test
    void stagesTemporaryWavAndDeletesItWhenCancelled() throws Exception {
        FakeMic mic = new FakeMic();
        TakeRecorder recorder = new TakeRecorder(mic);

        recorder.startTake();
        assertTrue(recorder.isRecording());
        Path staged = mic.wav;
        assertNotNull(staged);
        assertTrue(Files.exists(staged), "staging creates a private temp WAV");
        assertTrue(staged.getFileName().toString().startsWith("learn2playmusic-run-"));

        recorder.cancelTake();
        assertFalse(recorder.isRecording());
        assertFalse(Files.exists(staged), "cancelled runs leave no file behind");
    }

    @Test
    void stopTakeRetainsWavAndTrimUntilCallerDeletesIt() throws Exception {
        FakeMic mic = new FakeMic();
        TakeRecorder recorder = new TakeRecorder(mic);

        recorder.startTake();
        recorder.setTrimLeadNs(125_000_000L);
        TakeRecorder.Take take = recorder.stopTake();

        assertNotNull(take);
        assertFalse(recorder.isRecording());
        assertEquals(125_000_000L, take.trimLeadNs());
        assertTrue(Files.exists(take.wav()), "completed summary owns the staged WAV");
        take.delete();
        assertFalse(Files.exists(take.wav()));
        take.delete(); // idempotent
    }

    @Test
    void stagingWorksAgainAfterPreviousRunFinished() throws Exception {
        FakeMic mic = new FakeMic();
        TakeRecorder recorder = new TakeRecorder(mic);
        recorder.startTake();
        TakeRecorder.Take first = recorder.stopTake();
        first.delete();

        recorder.startTake();
        assertTrue(recorder.isRecording());
        Path second = mic.wav;
        assertNotEquals(first.wav(), second);
        recorder.cancelTake();
        assertFalse(Files.exists(second));
    }
}
