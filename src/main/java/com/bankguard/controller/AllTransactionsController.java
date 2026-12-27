package com.bankguard.controller;

import com.bankguard.dto.TransactionFilter;
import com.bankguard.exception.BankGuardException;
import com.bankguard.model.Transaction;
import com.bankguard.view.DataTable;
import com.bankguard.view.PagedTable;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Transactions of all customers, for administrators and analysts. Analysts start with the suspicious ones. */
final class AllTransactionsController extends PageController {
    private final boolean suspicious;
    private final TransactionFilterBar bar = new TransactionFilterBar(true, () -> search(true));
    private final PagedTable<Transaction> table;
    private TransactionFilter filter;

    AllTransactionsController(ShellController shell, boolean suspicious) {
        super(shell);
        this.suspicious = suspicious;
        DataTable<Transaction> t = TransactionTables.staff(shell, suspicious);
        table = new PagedTable<>(t, p -> app.transactions().all(session, filter, p, PagedTable.size()), m -> shell.toast(m, true));
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    @Override public Node view() {
        return page(title(suspicious ? "Suspicious transactions" : "All transactions", suspicious ? "Sorted by risk score at the start. Double click a row to see all rules." : "Double click a row to see details."), bar, table);
    }

    @Override public void refresh() {
        if (suspicious && filter == null) {
            filter = new TransactionFilter(null, null, null, null, null, null, null, null, TransactionFilter.Sort.RISK);
            table.open(0);
        } else {
            search(false);
        }
    }

    private void search(boolean first) {
        try {
            filter = bar.filter();
            if (first) table.open(0); else table.reload();
        } catch (BankGuardException e) {
            shell.toast(e.getMessage(), true);
        }
    }
}
