package com.bankguard.view;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.RiskCategory;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.util.Duration;

/**
 * The central picture of BankGuard: a scale from 0 to 100 on which each triggered rule adds its own block.
 * The dotted lines show where verification, review and blocking start, so the decision explains itself.
 */
public final class RiskLadder extends VBox {
    public RiskLadder(int score, RiskCategory category, List<RuleResult> results, RiskThresholds borders) {
        super(10);
        Label number = Ui.text(String.valueOf(score), "ladder-score");
        number.setMinWidth(Region.USE_PREF_SIZE);
        Label of = Ui.text("of 100", "muted");
        HBox head = Ui.row(10, number, of, Ui.badge(category));
        head.setAlignment(Pos.BASELINE_LEFT);
        getChildren().addAll(head, scale(category, results, borders));
        setAccessibleText("Risk score " + score + " of 100, category " + category);
    }

    private static Pane scale(RiskCategory category, List<RuleResult> results, RiskThresholds borders) {
        Pane p = new Pane();
        p.setMinHeight(58);
        p.setPrefHeight(58);
        p.setMinWidth(200);
        Region track = new Region();
        track.getStyleClass().add("ladder-track");
        track.setLayoutY(4);
        track.setPrefHeight(26);
        track.prefWidthProperty().bind(p.widthProperty());
        p.getChildren().add(track);
        int start = 0;
        for (RuleResult r : results) {
            if (r.contribution() == 0 || start >= 100) continue;
            int from = start;
            int size = Math.min(r.contribution(), 100 - start);
            start += size;
            Region block = new Region();
            block.getStyleClass().addAll("seg", "risk-" + category.name().toLowerCase());
            block.setLayoutY(4);
            block.setPrefHeight(26);
            block.layoutXProperty().bind(p.widthProperty().multiply(from / 100.0));
            block.prefWidthProperty().bind(p.widthProperty().multiply(size / 100.0));
            Tooltip t = new Tooltip(r.ruleName() + ": +" + r.contribution());
            t.setShowDelay(Duration.millis(80));
            Tooltip.install(block, t);
            p.getChildren().add(block);
        }
        mark(p, borders.medium(), "Verify");
        mark(p, borders.high(), "Review");
        mark(p, borders.critical(), "Block");
        return p;
    }

    private static void mark(Pane p, int at, String name) {
        Line l = new Line(0, 0, 0, 36);
        l.getStyleClass().add("ladder-tick");
        l.layoutXProperty().bind(p.widthProperty().multiply(at / 100.0));
        Label t = new Label(name + " " + at);
        t.getStyleClass().add("ladder-label");
        t.setLayoutY(38);
        t.layoutXProperty().bind(p.widthProperty().multiply(at / 100.0).subtract(t.widthProperty().divide(2)));
        p.getChildren().addAll(l, t);
    }

    /** All rules with points and reason. Triggered rules come first. */
    public static VBox reasons(List<RuleResult> results, boolean onlyTriggered) {
        VBox v = new VBox(10);
        for (RuleResult r : results) {
            if (onlyTriggered && !r.triggered()) continue;
            Label points = Ui.text(r.triggered() ? "+" + r.contribution() : "0", "badge", r.triggered() ? "bad" : "neutral");
            points.setMinWidth(44);
            points.setAlignment(Pos.CENTER);
            HBox line = new HBox(12, points, Ui.wide(new VBox(1, Ui.text(r.ruleName(), "strong"), Ui.text(r.explanation(), "muted", "small"))));
            line.setMinHeight(Region.USE_PREF_SIZE);
            v.getChildren().add(line);
        }
        if (v.getChildren().isEmpty()) v.getChildren().add(Ui.text("No rule was triggered.", "muted"));
        return v;
    }
}
