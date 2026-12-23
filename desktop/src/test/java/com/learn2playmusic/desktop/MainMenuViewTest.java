package com.learn2playmusic.desktop;

import com.learn2playmusic.core.scoring.Difficulty;
import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MainMenuViewTest {

    @Test
    void everyInstrumentHasABackgroundImageResource() {
        Set<String> paths = new HashSet<>();
        for (TransposingInstrument instrument : TransposingInstrument.values()) {
            String path = MainMenuView.backgroundResource(instrument);
            URL url = MainMenuView.class.getResource(path);
            assertNotNull(url, () -> "missing background for " + instrument + ": " + path);
            paths.add(path);
        }
        // Seven instrument rooms plus the empty room used for Concert Pitch.
        assertEquals(TransposingInstrument.values().length, paths.size());
    }

    @Test
    void optionSteppingWrapsInBothDirections() {
        assertEquals(1, ArrowSelector.nextIndex(0, 3, 1));
        assertEquals(0, ArrowSelector.nextIndex(2, 3, 1));
        assertEquals(2, ArrowSelector.nextIndex(0, 3, -1));
        assertEquals(0, ArrowSelector.nextIndex(0, 3, 0));
    }

    @Test
    void difficultyLabelsAreCapitalized() {
        assertEquals("Easy", UiChoices.difficultyLabel(Difficulty.EASY));
        assertEquals("Medium", UiChoices.difficultyLabel(Difficulty.MEDIUM));
        assertEquals("Hard", UiChoices.difficultyLabel(Difficulty.HARD));
    }

    @Test
    void difficultyGradesAreNeutralForMediumAndSubtleForOthers() {
        assertEquals(new MainMenuView.DifficultyGrade(0, 0, 0),
                MainMenuView.gradeFor(Difficulty.MEDIUM));
        assertTrue(MainMenuView.gradeFor(Difficulty.EASY).brightness() > 0);
        assertTrue(MainMenuView.gradeFor(Difficulty.HARD).brightness() < 0);
        assertEquals("tint-easy", MainMenuView.tintStyleClass(Difficulty.EASY));
        assertEquals("tint-medium", MainMenuView.tintStyleClass(Difficulty.MEDIUM));
        assertEquals("tint-hard", MainMenuView.tintStyleClass(Difficulty.HARD));
    }

    @Test
    void coverViewportFillsWideWindowsAndCropsVertically() {
        Rectangle2D viewport = MainMenuView.coverViewport(1248, 832, 1400, 900);
        assertNotNull(viewport);
        assertEquals(0.0, viewport.getMinX(), 1e-9);
        assertEquals(1248.0, viewport.getWidth(), 1e-9);
        assertTrue(viewport.getMinY() > 0, "should crop top/bottom slightly");
        assertEquals(832.0, viewport.getHeight() + viewport.getMinY() * 2, 1e-6);
        // Aspect ratio of the cropped region matches the view.
        assertEquals(1400.0 / 900.0, viewport.getWidth() / viewport.getHeight(), 1e-9);
    }

    @Test
    void coverViewportKeepsTheRightSideVisibleOnNarrowWindows() {
        Rectangle2D viewport = MainMenuView.coverViewport(1248, 832, 800, 900);
        assertNotNull(viewport);
        assertTrue(viewport.getMinX() > 0, "left side is cropped, instrument on right stays");
        assertEquals(1248.0, viewport.getMinX() + viewport.getWidth(), 1e-9);
        assertEquals(0.0, viewport.getMinY(), 1e-9);
        assertEquals(832.0, viewport.getHeight(), 1e-9);
        assertEquals(800.0 / 900.0, viewport.getWidth() / viewport.getHeight(), 1e-9);
    }

    @Test
    void coverViewportRejectsEmptySizes() {
        assertNull(MainMenuView.coverViewport(0, 832, 800, 900));
        assertNull(MainMenuView.coverViewport(1248, 832, 0, 900));
    }
}
