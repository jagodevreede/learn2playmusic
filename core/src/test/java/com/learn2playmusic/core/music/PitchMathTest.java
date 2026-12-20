package com.learn2playmusic.core.music;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchMathTest {

    @Test
    void convertsMidiNotesAndFrequenciesAroundTheReferencePitch() {
        assertEquals(440.0, PitchMath.midiToFrequency(69), 1e-9);
        assertEquals(261.625565, PitchMath.midiToFrequency(60), 1e-6);
        assertEquals(69, PitchMath.frequencyToNearestMidi(440.0));
        assertEquals(69, PitchMath.frequencyToNearestMidi(442.0, 442.0));
        assertEquals(0.0, PitchMath.centsFromNearest(442.0, 442.0), 1e-9);
    }

    @Test
    void invalidInputsHaveNoPitchResult() {
        assertEquals(-1, PitchMath.frequencyToNearestMidi(0));
        assertEquals(-1, PitchMath.frequencyToNearestMidi(Double.POSITIVE_INFINITY));
        assertTrue(Double.isNaN(PitchMath.midiToFrequency(Double.NaN)));
        assertTrue(Double.isNaN(PitchMath.centsBetween(440.0, Double.NaN)));
    }
}
