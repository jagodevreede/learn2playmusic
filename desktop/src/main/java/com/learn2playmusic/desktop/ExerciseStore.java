package com.learn2playmusic.desktop;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseMusicXml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Materialises generated exercises as plain MusicXML files under the app's
 * data directory so the rest of the app can keep treating every score as a
 * file (loading, engraving, recording, CLI). One file is rewritten whenever
 * the selected instrument changes its transposition.
 */
final class ExerciseStore {

    private ExerciseStore() { }

    static Path defaultRoot() {
        return Path.of(System.getProperty("user.home"), ".learn2playmusic", "exercises");
    }

    static Path write(Exercise exercise, TransposingInstrument instrument)
            throws IOException {
        return write(exercise, instrument, defaultRoot());
    }

    static Path write(Exercise exercise, TransposingInstrument instrument, Path root)
            throws IOException {
        Path file = fileFor(exercise, root);
        Files.createDirectories(file.getParent());
        String xml = ExerciseMusicXml.write(exercise, instrument.semitonesDown(),
                instrument.displayName());
        Files.writeString(file, xml, StandardCharsets.UTF_8);
        return file;
    }

    static Path fileFor(Exercise exercise, Path root) {
        return root.resolve(exercise.id() + ".xml");
    }

    /** Write the current visible Prima Vista chunk (one or two measures) for engraving. */
    static Path writeView(Exercise exercise, TransposingInstrument instrument,
                          boolean includeMetronome, boolean finalBarline)
            throws IOException {
        return writeView(exercise, instrument, defaultRoot(), includeMetronome, finalBarline);
    }

    static Path writeView(Exercise exercise, TransposingInstrument instrument, Path root)
            throws IOException {
        return writeView(exercise, instrument, root, true, true);
    }

    static Path writeView(Exercise exercise, TransposingInstrument instrument, Path root,
                          boolean includeMetronome, boolean finalBarline)
            throws IOException {
        Path file = root.resolve("prima-vista/_view.xml");
        Files.createDirectories(file.getParent());
        String xml = ExerciseMusicXml.write(exercise, instrument.semitonesDown(),
                instrument.displayName(), includeMetronome, finalBarline);
        Files.writeString(file, xml, StandardCharsets.UTF_8);
        return file;
    }
}
