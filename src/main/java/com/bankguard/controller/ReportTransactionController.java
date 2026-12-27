package com.bankguard.controller;

import com.bankguard.dto.TransactionFilter;
import com.bankguard.model.Transaction;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The customer picks an own transaction and tells the bank what is wrong. */
final class ReportTransactionController extends PageController {
    private final TextField reference = Ui.input("BG-...");
    private final TextArea reason = Ui.area("For example: I did not send this money.", 4);
    private final DataTable<Transaction> recent = new DataTable<Transaction>("list", "No transactions", "There is nothing to report yet.")
            .column("Reference", 140, Transaction::reference).time("Date", 165, Transaction::createdAt).column("Type", 90, t -> Text.label(t.type())).money("Amount", 120, Transaction::amount).badge("Status", 165, Transaction::status)
            .actions(90, t -> List.of(Ui.button("Choose", null, () -> choose(t))));

    ReportTransactionController(ShellController shell, String chosen) {
        super(shell);
        if (chosen != null) reference.setText(chosen);
    }

    private void choose(Transaction t) {
        reference.setText(t.reference());
        reason.requestFocus();
    }

    @Override public Node view() {
        VBox form = Ui.card(null, Ui.field("Transaction reference", reference), Ui.field("What happened?", reason), Ui.row(8, Ui.button("Send report", "flag", this::send, "primary")));
        return page(title("Report a transaction", "A fraud analyst checks your report. You get a message with the result."), Ui.grid(420, form, Ui.card("Your last transactions", recent.show(7))));
    }

    @Override public void refresh() { load(() -> app.transactions().history(session, null, TransactionFilter.none(), 0, 25).rows(), recent::rows); }

    private void send() {
        String r = reference.getText();
        String t = reason.getText();
        change(() -> app.investigations().report(session, r, t), "Report sent", () -> { reference.clear(); reason.clear(); shell.open("alerts"); });
    }
}
