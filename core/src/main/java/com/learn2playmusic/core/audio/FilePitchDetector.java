package com.learn2playmusic.core.audio;

import be.tarsos.dsp.AudioDispatcher;
import be.tarsos.dsp.AudioEvent;
import be.tarsos.dsp.io.jvm.AudioDispatcherFactory;
import be.tarsos.dsp.pitch.PitchDetectionHandler;
import be.tarsos.dsp.pitch.PitchDetectionResult;
import be.tarsos.dsp.pitch.PitchProcessor;
import com.learn2playmusic.core.model.Note;
import com.learn2playmusic.core.model.Score;
import com.learn2playmusic.core.music.PitchMath;
import com.learn2playmusic.core.parser.MusicXmlParser;
import com.learn2playmusic.core.scoring.ScoreResult;
import com.learn2playmusic.core.scoring.Difficulty;
import com.learn2playmusic.core.scoring.ScoringEngine;

import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline pitch/onset detection over a WAV file using TarsosDSP,
 * aligned against a parsed {@link Score} and scored via {@link ScoringEngine}.
 *
 * <p>Usage:
 * <pre>{@code
 * Score score = MusicXmlParser.parse(new File("piece.mxl"));
 * ScoreResult r = FilePitchDetector.scoreAudio(new File("take.wav"), score);
 * System.out.println(r);
 * }</pre>
 */
public final class FilePitchDetector {

    /** One pitch detection: timestamp, frequency, confidence. */
    public static final class Detection {
        public final double timeMs;
        public final float frequencyHz;
        public final double probability;

        public Detection(double timeMs, float frequencyHz, double probability) {
            this.timeMs = timeMs;
            this.frequencyHz = frequencyHz;
            this.probability = probability;
        }

        @Override
        public String toString() {
            return String.format("D(t=%dms, Hz=%.1f, prob=%.2f)",
                    (int) Math.round(timeMs), frequencyHz, probability);
        }
    }

    private static final int BUFFER_SIZE = 2048;
    private static final int OVERLAP = 1024;
    /** How close (ms) a detection must be to a note's expected start to count. */
    private static final double ONSET_WINDOW_MS = 150.0;

    private FilePitchDetector() { }

    /** Run YIN pitch detection over the whole file; returns detections in time order. */
    public static List<Detection> detect(File audioFile)
            throws IOException, UnsupportedAudioFileException {
        List<Detection> detections = new ArrayList<>();
        AudioDispatcher dispatcher = AudioDispatcherFactory.fromFile(audioFile, BUFFER_SIZE, OVERLAP);
        float sampleRate = dispatcher.getFormat().getSampleRate();
        dispatcher.addAudioProcessor(new PitchProcessor(
                PitchProcessor.PitchEstimationAlgorithm.YIN,
                sampleRate,
                BUFFER_SIZE,
                new PitchDetectionHandler() {
                    @Override
                    public void handlePitch(PitchDetectionResult res, AudioEvent event) {
                        if (res.isPitched()) {
                            detections.add(new Detection(
                                    event.getTimeStamp() * 1000.0,
                                    res.getPitch(),
                                    (double) res.getProbability()));
                        }
                    }
                }));
        dispatcher.run();
        return detections;
    }

    /** Convert a frequency in Hz to the nearest MIDI note number. */
    public static int freqToMidi(float freqHz) {
        return PitchMath.frequencyToNearestMidi(freqHz);
    }

    /**
     * Align raw detections to the expected notes of a score.
     * For each expected note, the closest detection within
     * {@code ONSET_WINDOW_MS} of its expected start time is chosen
     * (closest by absolute time difference wins).
     *
     * @return int[noteIndex][2] = {detectedAtMs, detectedMidiNote}; {-1,-1} when nothing matched.
     */
    public static int[][] alignToScore(List<Detection> detections, Score score) {
        List<Note> notes = score.getNotes();
        int[][] out = new int[notes.size()][2];
        double msPerDiv = (60000.0 / score.getTempoBpm()) / score.getDivisions();
        for (int i = 0; i < notes.size(); i++) {
            Note n = notes.get(i);
            if (n.isRest) {
                out[i][0] = -1;
                out[i][1] = -1;
                continue;
            }
            double expectedStartMs = n.startTick * msPerDiv;
            int expectedMidi = n.getMidiNote();
            Detection bestTime = null;
            double bestTimeDiff = Double.MAX_VALUE;
            Detection bestMidi = null;
            double bestMidiDiff = Double.MAX_VALUE;
            for (Detection d : detections) {
                double diff = Math.abs(d.timeMs - expectedStartMs);
                if (diff > ONSET_WINDOW_MS) continue;
                if (diff < bestTimeDiff) {
                    bestTimeDiff = diff;
                    bestTime = d;
                }
                int detMidi = freqToMidi(d.frequencyHz);
                if (detMidi == expectedMidi) {
                    if (diff < bestMidiDiff) {
                        bestMidiDiff = diff;
                        bestMidi = d;
                    }
                }
            }
            Detection best = bestMidi != null ? bestMidi : bestTime;
            if (best != null) {
                out[i][0] = (int) Math.round(best.timeMs);
                out[i][1] = freqToMidi(best.frequencyHz);
            } else {
                out[i][0] = -1;
                out[i][1] = -1;
            }
        }
        return out;
    }

    /** Detect pitch on an audio file and score it using the hard rules. */
    public static ScoreResult scoreAudio(File audioFile, Score score)
            throws IOException, UnsupportedAudioFileException {
        return scoreAudio(audioFile, score, Difficulty.HARD);
    }

    /** Detect pitch on an audio file and score it with the selected difficulty. */
    public static ScoreResult scoreAudio(File audioFile, Score score, Difficulty difficulty)
            throws IOException, UnsupportedAudioFileException {
        List<Detection> detections = detect(audioFile);
        int[][] aligned = alignToScore(detections, score);
        return ScoringEngine.evaluatePerformance(score, aligned, difficulty);
    }

    /** CLI: {@code FilePitchDetector <audio.wav> <score.mxl|xml>} */
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Usage: FilePitchDetector <audio-file> <score-file>");
            return;
        }
        File audioFile = new File(args[0]);
        Score score = MusicXmlParser.parse(new File(args[1]));
        List<Detection> detections = detect(audioFile);
        System.out.println("Detections: " + detections.size());
        for (Detection d : detections) System.out.println("  " + d);
        int[][] aligned = alignToScore(detections, score);
        ScoreResult result = ScoringEngine.evaluatePerformance(score, aligned, Difficulty.HARD);
        System.out.println(result);
    }
}
