package com.bankguard.controller;

import com.bankguard.dto.AnalystDashboard;
import com.bankguard.dto.NamedValue;
import com.bankguard.util.Money;
import com.bankguard.view.Charts;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

final class AnalystDashboardController extends PageController implements ShellController.LivePage {
    private final VBox body = new VBox(18);

    AnalystDashboardController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("Fraud monitoring", null, Ui.button("Refresh", "refresh", this::refresh), Ui.button("Open the queue", "warning", () -> shell.open("queue"), "primary")), body); }

    @Override public void refresh() { load(() -> app.analytics().analyst(session), this::show); }

    private void show(AnalystDashboard d) {
        Pane numbers = Ui.grid(200, Ui.tile("Open investigations", "" + d.pendingInvestigations(), null), Ui.tile("Critical alerts", "" + d.critical(), null), Ui.tile("Suspicious transactions", "" + d.suspicious(), "of " + d.evaluated() + " checked"), Ui.tile("Blocked", "" + d.blocked(), "not always real fraud"),
                Ui.tile("Confirmed fraud", "" + d.confirmed(), null), Ui.tile("False positives", "" + d.falsePositives(), null), Ui.tile("Average risk score", d.averageScore().toPlainString(), "of 100"), Ui.tile("Loss prevented", Money.compact(d.lossPrevented()), "simulated estimate"));
        Map<String, BigDecimal> known = d.scoreBands().stream().collect(Collectors.toMap(NamedValue::name, NamedValue::value));
        List<NamedValue> bands = new ArrayList<>();
        for (int from = 0; from < 100; from += 10) bands.add(new NamedValue(from == 90 ? "90–100" : from + "–" + (from + 9), known.getOrDefault("" + from, BigDecimal.ZERO)));
        body.getChildren().setAll(numbers,
                Ui.grid(310, Ui.card("Risk categories", Charts.pie(d.riskDistribution(), false, true, "Share of the risk categories")), Ui.card("Alerts per month", Charts.lines(d.trend(), "All alerts", "Confirmed fraud", false, "Alerts and confirmed fraud of each month")),
                        Ui.card("Most triggered rules", Charts.ranking(d.topRules(), false))),
                Ui.grid(400, Ui.card("Risk scores of all transactions", Charts.bars(bands, false, "Number of transactions for each band of ten points")), Ui.card("Customers with high-risk alerts", Charts.ranking(d.riskyCustomers(), false))),
                Ui.card("Last alerts", AlertTables.create(shell, true).rows(d.recent()).show(Math.max(3, d.recent().size()))));
    }
}
