package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.core.exercise.Exercise;
import com.learn2playmusic.core.exercise.ExerciseNote;
import java.util.List;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Tiny schematic staff drawn inside a level tile: five staff lines plus an
 * evenly sampled set of the exercise's written notes, so the player can see
 * the shape of a scale/arpeggio before opening it.
 */
final class LevelScorePreview extends Canvas {

    private static final int MAX_NOTES = 10;
    private static final Color STAFF = Color.web("#ffe8c2", 0.20);
    private static final Color NOTE = Color.web("#fff2d8", 0.90);

    LevelScorePreview(Exercise exercise, double width, double height) {
        super(width, height);
        setMouseTransparent(true);
        draw(exercise, width, height);
    }

    private void draw(Exercise exercise, double width, double height) {
        GraphicsContext g = getGraphicsContext2D();
        double centerY = height / 2.0;
        double lineGap = 3.2;
        g.setStroke(STAFF);
        g.setLineWidth(0.8);
        for (int i = -2; i <= 2; i++) {
            double y = centerY + i * lineGap;
            g.strokeLine(2, y, width - 2, y);
        }

        List<ExerciseNote> notes = exercise.notes();
        int shown = Math.min(MAX_NOTES, notes.size());
        int lowMidi = exercise.lowest().midi();
        int highMidi = exercise.highest().midi();
        double midMidi = (lowMidi + highMidi) / 2.0;
        double range = Math.max(7.0, highMidi - lowMidi);
        double halfHeight = Math.max(9.0, height * 0.38);

        for (int k = 0; k < shown; k++) {
            int noteIndex = shown == 1 ? 0
                    : (int) Math.round(k * (notes.size() - 1.0) / (shown - 1));
            ExerciseNote note = notes.get(noteIndex);
            double x = shown == 1 ? width / 2.0
                    : 9 + k * (width - 18.0) / (shown - 1);
            double ratio = (note.pitch().midi() - midMidi) / range;
            double y = centerY - ratio * 2.0 * halfHeight;
            y = Math.max(9.0, Math.min(height - 4.0, y));

            g.setStroke(NOTE);
            g.setLineWidth(1.1);
            if (Math.abs(y - centerY) > 2.0 * lineGap) {
                double ledgerY = Math.round((y - centerY) / lineGap) * lineGap + centerY;
                g.strokeLine(x - 5.5, ledgerY, x + 5.5, ledgerY);
            }

            boolean hollow = note.ticks() >= ExerciseNote.HALF;
            g.setFill(hollow ? Color.TRANSPARENT : NOTE);
            g.fillOval(x - 3.4, y - 2.2, 6.8, 4.4);
            g.strokeOval(x - 3.4, y - 2.2, 6.8, 4.4);
            if (note.ticks() < ExerciseNote.WHOLE) {
                g.strokeLine(x + 2.9, y, x + 2.9, y - 8.0);
            }
        }
    }
}
