package com.bankguard.controller;

import com.bankguard.dto.AlertFilter;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.RiskCategory;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;

/** Open work first, ordered by a PriorityQueue: highest score, then the oldest. The second view shows all alerts with filters. */
final class QueueController extends PageController implements ShellController.LivePage {
    private final TextField customer = Ui.input("Customer, ID or reference");
    private final ComboBox<Optional<RiskCategory>> category = Ui.filter("All risks", RiskCategory.values());
    private final ComboBox<Optional<AlertStatus>> status = Ui.filter("All statuses", AlertStatus.values());
    private final DatePicker from = Ui.date("From date", null);
    private final DatePicker to = Ui.date("To date", null);
    private final CheckBox finished = new CheckBox("Include finished cases");
    private final DataTable<FraudAlert> table;

    QueueController(ShellController shell) {
        super(shell);
        table = AlertTables.create(shell, false);
        table.setPrefHeight(560);
        customer.setPrefWidth(220);
        customer.setOnAction(e -> refresh());
        for (ComboBox<?> c : List.of(category, status)) c.setOnAction(e -> refresh());
        finished.setOnAction(e -> refresh());
    }

    @Override public Node view() {
        FlowPane bar = new FlowPane(8, 8, customer, category, status, from, to, Ui.button("Search", "search", this::refresh, "primary"), finished);
        bar.setRowValignment(javafx.geometry.VPos.CENTER);
        return page(title("Investigation queue", "The most urgent case is at the top: highest risk score, then the oldest.", Ui.button("Take the next case", "check", this::next, "primary")), bar, table);
    }

    private AlertFilter filter() { return new AlertFilter(customer.getText(), category.getValue().orElse(null), status.getValue().orElse(null), from.getValue(), to.getValue()); }

    @Override public void refresh() {
        AlertFilter f = filter();
        boolean all = finished.isSelected() || f.status() != null && !f.status().isActive();
        load(() -> all ? app.investigations().alerts(session, f) : app.investigations().queue(session, f), table::rows);
    }

    private void next() {
        load(() -> {
            Optional<FraudAlert> open = app.investigations().queue(session, AlertFilter.none()).stream().filter(a -> a.status() == AlertStatus.OPEN).findFirst();
            open.ifPresent(a -> app.investigations().take(session, a.id()));
            return open;
        }, a -> {
            if (a.isPresent()) shell.open(new InvestigationController(shell, a.get().id()), "case");
            else shell.toast("There is no open case without an analyst.", false);
        });
    }
}
