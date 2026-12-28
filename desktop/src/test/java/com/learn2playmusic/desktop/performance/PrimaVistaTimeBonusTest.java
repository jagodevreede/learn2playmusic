package com.learn2playmusic.desktop.performance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrimaVistaTimeBonusTest {

    @Test
    void idealIsSixteenBarsOfQuarterNotesAtSeventyTwoBpm() {
        assertEquals(53_333L, PrimaVistaTimeBonus.idealDurationMs());
        assertEquals(53_333.333, PrimaVistaTimeBonus.IDEAL_DURATION_MS, 0.01);
        assertEquals(100, PrimaVistaTimeBonus.MAX_BONUS);
    }

    @Test
    void bonusIsFullThroughIdealThenDrainsLinearlyToZeroAtTwiceTheTime() {
        double ideal = PrimaVistaTimeBonus.IDEAL_DURATION_MS;
        assertEquals(100, PrimaVistaTimeBonus.bonusFor(0));
        assertEquals(100, PrimaVistaTimeBonus.bonusFor(ideal - 1000));
        assertEquals(100, PrimaVistaTimeBonus.bonusFor(ideal));
        assertEquals(75, PrimaVistaTimeBonus.bonusFor(ideal * 1.25));
        assertEquals(50, PrimaVistaTimeBonus.bonusFor(ideal * 1.5));
        assertEquals(25, PrimaVistaTimeBonus.bonusFor(ideal * 1.75));
        assertEquals(0, PrimaVistaTimeBonus.bonusFor(ideal * 2.0));
        assertEquals(0, PrimaVistaTimeBonus.bonusFor(ideal * 3.0));

        assertEquals(1.0, PrimaVistaTimeBonus.fractionFor(ideal), 1e-9);
        assertEquals(0.5, PrimaVistaTimeBonus.fractionFor(ideal * 1.5), 1e-9);
        assertEquals(0.0, PrimaVistaTimeBonus.fractionFor(ideal * 2.0), 1e-9);
    }

    @Test
    void clampsInvalidEdgeCases() {
        assertEquals(100, PrimaVistaTimeBonus.bonusFor(-5));
        assertEquals(0, PrimaVistaTimeBonus.bonusFor(Double.POSITIVE_INFINITY));
        assertEquals(0, PrimaVistaTimeBonus.bonusFor(Double.NaN));
    }
}
