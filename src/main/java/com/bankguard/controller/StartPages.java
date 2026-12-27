package com.bankguard.controller;

import com.bankguard.dto.RuleResult;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.RiskCategory;
import com.bankguard.view.Icons;
import com.bankguard.view.RiskLadder;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Pages that need no login: loading, welcome and the help page when MySQL cannot be reached. */
public final class StartPages {
    private StartPages() { }

    private static StackPane dark(Node content) {
        StackPane p = new StackPane(content);
        p.getStyleClass().add("start");
        p.setPadding(new Insets(40));
        return p;
    }

    private static HBox brand(double size) {
        Node icon = Icons.of("shield", size);
        icon.setStyle("-icon: #4CC7B9;");
        ((StackPane) icon).getChildren().getFirst().setStyle("-fx-fill: #4CC7B9;");
        return Ui.row(12, icon, Ui.text("BankGuard", "headline"));
    }

    public static Node loading() {
        ProgressIndicator p = new ProgressIndicator();
        p.setMaxSize(40, 40);
        VBox v = Ui.column(20, brand(44), p, Ui.text("Connecting to MySQL", "on-dark"));
        v.setAlignment(Pos.CENTER);
        ((HBox) v.getChildren().getFirst()).setAlignment(Pos.CENTER);
        return dark(v);
    }

    public static Node welcome(Runnable login, Runnable register) {
        VBox left = Ui.column(18, brand(44), Ui.text("Smart Banking and Fraud Detection System", "lead", "strong"),
                Ui.text("Secure Transactions. Intelligent Detection. Trusted Banking.", "lead"),
                Ui.text("Send simulated money, and see for each payment which of twelve fixed rules made it safe or suspicious.", "lead"),
                Ui.row(12, Ui.button("Log in", null, login, "primary", "large"), Ui.button("Open an account", null, register, "on-dark", "large")),
                Ui.text("Educational simulation. No real bank, no real money, no UPI.", "on-dark", "small"));
        left.setMaxWidth(520);
        left.setAlignment(Pos.CENTER_LEFT);
        List<RuleResult> example = List.of(new RuleResult("A", "Unusually large transaction", true, 30, "₹85,000.00 is 16 times the customer's average."), new RuleResult("B", "Rapid transactions", true, 25, "4 transactions within 10 minutes (limit 4)."),
                new RuleResult("C", "New beneficiary, high value", true, 20, "The beneficiary was added 1 hour ago."), new RuleResult("D", "Unusual transaction time", true, 10, "The time 02:10 is at night."));
        VBox card = Ui.card("Example: how a decision is made", new RiskLadder(85, RiskCategory.CRITICAL, example, RiskThresholds.DEFAULT), RiskLadder.reasons(example, true), Ui.notice("bad", "Blocked. The payment stops before any money moves."));
        card.setMaxWidth(470);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        HBox h = new HBox(64, left, card);
        h.setAlignment(Pos.CENTER);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(card, Priority.ALWAYS);
        return dark(h);
    }

    public static Node databaseProblem(String problem, Runnable retry) {
        VBox card = Ui.card("BankGuard cannot open its database", Ui.notice("bad", problem),
                Ui.text("Check these points", "strong"),
                Ui.text("1.  Is the MySQL service running? Press Win + R, type services.msc and start MySQL84."),
                Ui.text("2.  Is there a .env file in the project folder with DB_HOST, DB_PORT, DB_NAME, DB_USER and DB_PASSWORD?"),
                Ui.text("3.  Did you run scripts\\setup.ps1 once?"),
                Ui.row(10, Ui.button("Try again", "refresh", retry, "primary")));
        card.setMaxWidth(620);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        return dark(card);
    }
}
