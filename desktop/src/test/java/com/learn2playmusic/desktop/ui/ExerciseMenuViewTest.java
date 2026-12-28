package com.learn2playmusic.desktop.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExerciseMenuViewTest {

    @Test
    void movesHorizontallyWithinARowWithWrap() {
        assertEquals(1, ExerciseMenuView.move(0, 8, 4, 1, 0));
        assertEquals(0, ExerciseMenuView.move(3, 8, 4, 1, 0));
        assertEquals(3, ExerciseMenuView.move(0, 8, 4, -1, 0));
        assertEquals(2, ExerciseMenuView.move(2, 8, 4, 0, 0));
    }

    @Test
    void shortLastRowWrapsToItsExistingTiles() {
        assertEquals(0, ExerciseMenuView.move(2, 3, 4, 1, 0));
        assertEquals(2, ExerciseMenuView.move(0, 3, 4, -1, 0));
        assertEquals(0, ExerciseMenuView.move(3, 6, 4, 1, 0));
        assertEquals(2, ExerciseMenuView.move(1, 6, 4, 1, 0));
        assertEquals(5, ExerciseMenuView.move(4, 6, 4, 1, 0));
    }

    @Test
    void movesVerticallyWithRowWrapAndClampsToLastTile() {
        assertEquals(4, ExerciseMenuView.move(0, 8, 4, 0, 1));
        assertEquals(0, ExerciseMenuView.move(4, 8, 4, 0, 1));
        assertEquals(4, ExerciseMenuView.move(0, 8, 4, 0, -1));
        assertEquals(5, ExerciseMenuView.move(3, 6, 4, 0, 1));
        assertEquals(5, ExerciseMenuView.move(2, 6, 4, 0, 1));
    }

    @Test
    void emptyGridStaysAtZero() {
        assertEquals(0, ExerciseMenuView.move(0, 0, 4, 1, 0));
        assertEquals(0, ExerciseMenuView.move(0, 1, 4, 0, 0));
    }
}
