package com.bankguard.controller;

import com.bankguard.model.FraudAlert;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import javafx.scene.Node;

final class MyAlertsController extends PageController implements ShellController.LivePage {
    private final DataTable<FraudAlert> table;

    MyAlertsController(ShellController shell) {
        super(shell);
        table = new DataTable<FraudAlert>("shield", "No fraud alerts", "All your transactions looked normal so far.")
                .column("Reference", 140, FraudAlert::reference).time("Date", 165, FraudAlert::createdAt).column("Created by", 130, a -> a.source().equals("ENGINE") ? "Automatic check" : "Your report").money("Amount", 120, FraudAlert::amount)
                .badge("Transaction", 165, FraudAlert::transactionStatus).badge("Investigation", 165, FraudAlert::status).badge("Result", 150, FraudAlert::outcome).onOpen(a -> TransactionTables.show(shell, a.transactionId()));
    }

    @Override public Node view() { return page(title("Fraud alerts", "Your transactions that the bank checks or has checked.", Ui.button("Report a transaction", "flag", () -> shell.open("report"), "primary")), table); }

    @Override public void refresh() { load(() -> app.investigations().myAlerts(session), table::rows); }
}
