package com.learn2playmusic.desktop.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TunerViewTest {

    @Test
    void gaugeFractionMatchesMeterScale() {
        assertEquals(0.0, TunerView.gaugeFraction(-48.0), 1e-9);
        assertEquals(0.375, TunerView.gaugeFraction(-30.0), 1e-9);
        assertEquals(1.0, TunerView.gaugeFraction(0.0), 1e-9);
        assertEquals(0.0, TunerView.gaugeFraction(-100.0), 1e-9);
        assertEquals(1.0, TunerView.gaugeFraction(10.0), 1e-9);
    }

    @Test
    void draggingMapsGaugePositionToQuantisedCutoff() {
        assertEquals(-48.0, TunerView.cutoffDbfsFromGaugeX(-20.0), 1e-9);
        assertEquals(0.0, TunerView.cutoffDbfsFromGaugeX(TunerView.METER_WIDTH + 50.0), 1e-9);
        assertEquals(-30.0,
                TunerView.cutoffDbfsFromGaugeX(TunerView.gaugeFraction(-30.0) * TunerView.METER_WIDTH),
                1e-9);
        // Positions between half-dB steps quantise to the nearest 0.5 dB.
        double xForMinus125 = TunerView.gaugeFraction(-12.5) * TunerView.METER_WIDTH;
        assertEquals(-12.5, TunerView.cutoffDbfsFromGaugeX(xForMinus125), 1e-9);
        assertEquals(-30.0,
                TunerView.cutoffDbfsFromGaugeX(TunerView.METER_WIDTH * 0.376),
                1e-9);
    }

    @Test
    void cutoffLabelFormatsWholeAndHalfDecibels() {
        assertEquals("-30 dBFS", TunerView.formatCutoffDb(-30.0));
        assertEquals("-29.5 dBFS", TunerView.formatCutoffDb(-29.5));
    }
}
