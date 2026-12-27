package com.bankguard.controller;

import com.bankguard.dto.TransactionFilter;
import com.bankguard.exception.BankGuardException;
import com.bankguard.model.Transaction;
import com.bankguard.view.PagedTable;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class HistoryController extends PageController {
    private final TransactionFilterBar bar = new TransactionFilterBar(false, () -> search(true));
    private TransactionFilter filter = TransactionFilter.none();
    private final PagedTable<Transaction> table;

    HistoryController(ShellController shell) {
        super(shell);
        table = new PagedTable<>(TransactionTables.customer(shell, false), p -> app.transactions().history(session, null, filter, p, PagedTable.size()), m -> shell.toast(m, true));
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    @Override public Node view() { return page(title("Transactions", "Double click a row to see details, enter a code or save a receipt."), bar, table); }

    @Override public void refresh() { search(false); }

    private void search(boolean first) {
        try {
            filter = bar.filter();
            if (first) table.open(0); else table.reload();
        } catch (BankGuardException e) {
            shell.toast(e.getMessage(), true);
        }
    }
}
