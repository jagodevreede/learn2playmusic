package com.learn2playmusic.desktop.exercise;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseMusicXml;
import com.learn2playmusic.desktop.settings.TransposingInstrument;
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
public final class ExerciseStore {

    private ExerciseStore() { }

    public static Path defaultRoot() {
        return Path.of(System.getProperty("user.home"), ".learn2playmusic", "exercises");
    }

    public static Path write(Exercise exercise, TransposingInstrument instrument)
            throws IOException {
        return write(exercise, instrument, defaultRoot());
    }

    public static Path write(Exercise exercise, TransposingInstrument instrument, Path root)
            throws IOException {
        Path file = fileFor(exercise, root);
        Files.createDirectories(file.getParent());
        String xml = ExerciseMusicXml.write(exercise, instrument.semitonesDown(),
                instrument.displayName());
        Files.writeString(file, xml, StandardCharsets.UTF_8);
        return file;
    }

    public static Path fileFor(Exercise exercise, Path root) {
        return root.resolve(exercise.id() + ".xml");
    }
}
