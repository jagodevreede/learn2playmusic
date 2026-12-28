package com.learn2playmusic.desktop.ui;

import com.learn2playmusic.desktop.performance.PerformanceReport;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * Completion overlay shown after the final note's release or a manual Stop: a
 * compact performance summary, a selectable per-note Details text view,
 * on-demand file Export, and Restart.
 */
public final class PerformanceSummaryView extends StackPane {

    public interface Listener {
        void onExport();
        void onRestart();
        void onClose();
    }

    private final Label kickerLabel = label("", "summary-kicker");
    private final Label titleLabel = label("", "summary-title");
    private final Label scoreLabel = label("", "summary-score");
    private final Label breakdownLabel = label("", "summary-breakdown");
    private final Label bonusInfoLabel = label("", "summary-hint");
    private final Label notesLabel = label("", "summary-stat");
    private final Label errorsLabel = label("", "summary-stat");
    private final Label timeLabel = label("", "summary-stat");
    private final Label exportHint = label("", "summary-hint");
    private final Label exportStatus = label("", "summary-status");
    private final TextArea detailsArea = new TextArea();
    private final Button detailsBtn = new Button("Details");
    private final Button exportBtn = new Button("Export\u2026");
    private final Button restartBtn = new Button("\u21BB Restart");
    private final Button closeBtn = new Button("Close");
    private final Listener listener;

    private static final Color SCORE_LOW = Color.web("#ef6b6b");
    private static final Color SCORE_HIGH = Color.web("#a9e6c4");

    private PerformanceReport report;

    public PerformanceSummaryView(Listener listener) {
        this.listener = listener;
        getStyleClass().add("summary-overlay");
        setAlignment(Pos.CENTER);
        setFocusTraversable(true);

        detailsBtn.getStyleClass().add("glass-button");
        exportBtn.getStyleClass().add("primary-button");
        restartBtn.getStyleClass().add("secondary-button");
        closeBtn.getStyleClass().add("secondary-button");

        detailsArea.setEditable(false);
        detailsArea.setWrapText(false);
        detailsArea.setPrefColumnCount(120);
        detailsArea.setPrefRowCount(15);
        detailsArea.getStyleClass().add("summary-details");
        detailsArea.setVisible(false);
        detailsArea.setManaged(false);

        exportStatus.setWrapText(true);
        exportStatus.getStyleClass().add("summary-status");

        HBox actions = new HBox(10, detailsBtn, exportBtn, restartBtn, closeBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(8, kickerLabel, titleLabel, scoreLabel,
                breakdownLabel, bonusInfoLabel,
                notesLabel, errorsLabel, timeLabel,
                spacer(4), exportHint, actions, exportStatus, detailsArea);
        card.getStyleClass().add("summary-card");
        card.setAlignment(Pos.TOP_LEFT);
        card.setMaxWidth(940);
        card.setPrefWidth(900);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        getChildren().add(card);

        detailsBtn.setOnAction(e -> toggleDetails());
        exportBtn.setOnAction(e -> {
            if (this.listener != null) this.listener.onExport();
        });
        restartBtn.setOnAction(e -> {
            if (this.listener != null) this.listener.onRestart();
        });
        closeBtn.setOnAction(e -> {
            if (this.listener != null) this.listener.onClose();
        });
    }

    /** Populate and reset the overlay for a completed or stopped run. */
    public void showReport(PerformanceReport report, boolean primaVista, boolean completed,
                           boolean hasAudio, boolean hasMusicXml) {
        this.report = report;
        String kicker = primaVista ? "PRIMA VISTA " : "EXERCISE ";
        kickerLabel.setText(kicker + (completed ? "COMPLETE" : "STOPPED"));
        titleLabel.setText(report.title());
        double percent = report.scorePercent();
        scoreLabel.setText(String.format(Locale.ROOT, "%.0f / %.0f  (%.1f%%)",
                report.score(), report.maxScore(), percent));
        Color scoreColor = scoreColor(percent);
        scoreLabel.setStyle(String.format(Locale.ROOT, "-fx-text-fill: #%02x%02x%02x;",
                Math.round(scoreColor.getRed() * 255.0),
                Math.round(scoreColor.getGreen() * 255.0),
                Math.round(scoreColor.getBlue() * 255.0)));
        if (report.hasTimeBonus()) {
            breakdownLabel.setText(String.format(Locale.ROOT,
                    "Note score %.0f / %.0f   +   Time bonus %d / %d",
                    report.noteScore(), report.noteMaxScore(),
                    report.timeBonus(), report.timeBonusMax()));
            bonusInfoLabel.setText(String.format(Locale.ROOT,
                    "Finished in %.2f s   \u00B7   full bonus through %.2f s   \u00B7   bonus reaches 0 at %.2f s",
                    report.totalPlayedMs() / 1000.0,
                    report.idealDurationMs() / 1000.0,
                    report.idealDurationMs() * 2.0 / 1000.0));
            setVisible(breakdownLabel, true);
            setVisible(bonusInfoLabel, true);
        } else {
            breakdownLabel.setText("");
            bonusInfoLabel.setText("");
            setVisible(breakdownLabel, false);
            setVisible(bonusInfoLabel, false);
        }
        notesLabel.setText(String.format(Locale.ROOT,
                "Good notes: %d   \u00B7   Wrong notes: %d",
                report.goodNoteCount(), report.wrongNoteCount()));
        errorsLabel.setText(String.format(Locale.ROOT,
                "Pitch errors: %d   \u00B7   Timing errors: %d   \u00B7   Best streak: %d",
                report.pitchErrorCount(), report.timingErrorCount(), report.bestStreak()));
        timeLabel.setText(String.format(Locale.ROOT,
                "Total time: %.2f s   \u00B7   Average note: expected %.0f ms, played %.0f ms",
                report.totalPlayedMs() / 1000.0,
                report.averageExpectedDurationMs(), report.averagePlayedDurationMs()));

        if (hasAudio && hasMusicXml) {
            exportHint.setText("Export saves this run's MP3 and its MusicXML score.");
        } else if (hasAudio) {
            exportHint.setText("Export saves this run's MP3.");
        } else if (hasMusicXml) {
            exportHint.setText("Audio was not captured; Export saves this run's MusicXML score.");
        } else {
            exportHint.setText("No audio or MusicXML was captured for this run.");
        }
        exportStatus.setText("");
        exportStatus.getStyleClass().remove("error");
        exportBtn.setDisable(!hasAudio && !hasMusicXml);
        exportBtn.setText("Export\u2026");
        detailsBtn.setText("Details");
        detailsArea.setText(report.detailsText());
        detailsArea.setVisible(false);
        detailsArea.setManaged(false);
    }

    public void toggleDetails() {
        boolean show = !detailsArea.isVisible();
        detailsArea.setVisible(show);
        detailsArea.setManaged(show);
        detailsBtn.setText(show ? "Hide details" : "Details");
        if (show && report != null) {
            detailsArea.setText(report.detailsText());
            detailsArea.positionCaret(0);
        }
    }

    public void setExporting(boolean exporting) {
        exportBtn.setDisable(exporting);
        exportBtn.setText(exporting ? "Exporting\u2026" : "Export\u2026");
    }

    public void setExportStatus(String text, boolean error) {
        exportStatus.setText(text == null ? "" : text);
        exportStatus.getStyleClass().remove("error");
        if (error) exportStatus.getStyleClass().add("error");
    }

    /** Red at 0%, blending through warm hues to the green at 100%. */
    static Color scoreColor(double percent) {
        double t = Math.max(0.0, Math.min(1.0, percent / 100.0));
        double hue = t * SCORE_HIGH.getHue();
        double saturation = SCORE_LOW.getSaturation()
                + t * (SCORE_HIGH.getSaturation() - SCORE_LOW.getSaturation());
        double brightness = SCORE_LOW.getBrightness()
                + t * (SCORE_HIGH.getBrightness() - SCORE_LOW.getBrightness());
        return Color.hsb(hue, saturation, brightness);
    }

    private static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    private static void setVisible(Label label, boolean visible) {
        label.setVisible(visible);
        label.setManaged(visible);
    }

    private static Region spacer(double height) {
        Region region = new Region();
        region.setMinHeight(height);
        region.setPrefHeight(height);
        return region;
    }
}
