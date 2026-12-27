package com.bankguard.controller;

import com.bankguard.model.FraudAlert;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import java.util.List;

final class AlertTables {
    private AlertTables() { }

    static DataTable<FraudAlert> create(ShellController shell, boolean small) {
        DataTable<FraudAlert> t = new DataTable<FraudAlert>("shield", "No alerts", "There is nothing to investigate here.")
                .column("Risk", 55, true, FraudAlert::riskScore, String::valueOf).badge("Category", 90, FraudAlert::category).badge("Case", 155, FraudAlert::status).column("Customer", 145, FraudAlert::customerName).money("Amount", 110, FraudAlert::amount).time("Created", 168, FraudAlert::createdAt)
                .actions(75, a -> List.of(Ui.button("Open", null, () -> shell.open(new InvestigationController(shell, a.id()), "case"))));
        if (!small) t.badge("Transaction", 160, FraudAlert::transactionStatus).column("Analyst", 120, a -> Text.orDash(a.analystName())).column("Reference", 150, FraudAlert::reference).column("Source", 120, a -> a.source().equals("ENGINE") ? "Fraud engine" : "Customer");
        return t.onOpen(a -> shell.open(new InvestigationController(shell, a.id()), "case"));
    }
}
