package com.learn2playmusic.core.exercise;

/** Inclusive written-pitch interval used by one Prima Vista register band. */
public record PrimaVistaBand(int lowMidi, int highMidi) {

    public PrimaVistaBand {
        if (lowMidi < 0 || highMidi > 127 || lowMidi > highMidi) {
            throw new IllegalArgumentException("Invalid Prima Vista band: " + lowMidi + ".." + highMidi);
        }
    }
}
