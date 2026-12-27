package com.bankguard.controller;

import com.bankguard.dto.RuleResult;
import com.bankguard.dto.TransactionDetails;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.Role;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.RiskLadder;
import com.bankguard.view.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Tables and detail windows for transactions, shared by several pages. */
final class TransactionTables {
    private TransactionTables() { }

    static DataTable<Transaction> customer(ShellController shell, boolean small) {
        DataTable<Transaction> t = new DataTable<>("list", "No transactions", "Transactions appear here after your first deposit.");
        if (!small) t.column("ID", 60, true, Transaction::id, String::valueOf);
        t.column("Reference", 150, Transaction::reference).time("Date", 168, Transaction::createdAt).column("Type", 95, x -> Text.label(x.type())).money("Amount", 115, Transaction::amount).badge("Status", 160, Transaction::status);
        t.column("Details", 220, x -> other(x) + (x.description() == null ? "" : ", " + x.description()));
        if (!small) t.column("From", 125, x -> Text.orDash(x.senderNumber())).column("To", 125, x -> Text.orDash(x.receiverNumber()));
        return t.onOpen(x -> show(shell, x.id()));
    }

    /** @param analyse adds a button that opens the risk analysis */
    static DataTable<Transaction> staff(ShellController shell, boolean analyse) {
        DataTable<Transaction> t = new DataTable<Transaction>("list", "No transactions found", "Change the filter to see more.")
                .column("ID", 60, true, Transaction::id, String::valueOf).column("Reference", 150, Transaction::reference).time("Date", 168, Transaction::createdAt).column("Type", 95, x -> Text.label(x.type())).money("Amount", 115, Transaction::amount)
                .column("Risk", 55, true, Transaction::riskScore, String::valueOf).badge("Category", 90, Transaction::riskCategory).badge("Status", 160, Transaction::status);
        if (analyse) t.actions(95, x -> x.riskScore() == null ? List.of() : List.of(Ui.button("Analyse", null, () -> shell.open(new RiskAnalysisController(shell, x.id()), "risk"))));
        return t.column("Sender", 140, x -> Text.orDash(x.senderName())).column("Receiver", 140, x -> Text.orDash(x.receiverName())).onOpen(x -> show(shell, x.id()));
    }

    private static String other(Transaction t) { return t.type() != TransactionType.TRANSFER ? "Own account" : Text.orDash(t.senderName()) + " to " + Text.orDash(t.receiverName()); }

    /** Loads one transaction and shows it. What is visible depends on the role, and the service decides this. */
    static void show(ShellController shell, long id) {
        PageController page = shell.current();
        page.load(() -> shell.app().transactions().details(shell.session(), id), d -> {
            if (shell.session().role() == Role.CUSTOMER) {
                Dialogs.message(shell.window(), "Transaction " + d.transaction().reference(), customerDetails(shell, page, d));
            } else {
                page.load(() -> shell.app().investigations().thresholds(shell.session()), b -> Dialogs.message(shell.window(), "Transaction " + d.transaction().reference(), staffDetails(d, b)));
            }
        });
    }

    static Node facts(Transaction t) {
        List<String> f = new ArrayList<>(List.of("Transaction ID", "" + t.id(), "Type", Text.label(t.type()), "Amount", Money.format(t.amount()), "Created", Dates.format(t.createdAt())));
        if (t.senderNumber() != null) f.addAll(List.of("From", t.senderName() + ", " + t.senderNumber()));
        if (t.receiverNumber() != null) f.addAll(List.of("To", t.receiverName() + ", " + t.receiverNumber()));
        if (t.description() != null) f.addAll(List.of("Description", t.description()));
        if (t.device() != null) f.addAll(List.of("Device, place (simulated)", t.device() + ", " + t.location()));
        if (t.failureReason() != null) f.addAll(List.of("Reason", t.failureReason()));
        return Ui.facts(f.toArray(String[]::new));
    }

    private static Node customerDetails(ShellController shell, PageController page, TransactionDetails d) {
        Transaction t = d.transaction();
        VBox v = Ui.column(14, Ui.row(8, Ui.badge(t.status())), facts(t));
        if (!d.rules().isEmpty()) v.getChildren().add(Ui.notice("info", "What was unusual: " + d.rules().stream().map(RuleResult::ruleName).collect(Collectors.joining(", ")) + "."));
        HBox buttons = Ui.row(8, Ui.button("Save receipt", "file", () -> page.export(() -> shell.app().reports().receipt(shell.session(), shell.app().transactions(), t.id()), "Receipt " + t.reference(), false)));
        if (t.status() == TransactionStatus.VERIFICATION_REQUIRED) buttons.getChildren().add(Ui.button("Enter code", "lock", () -> { close(v); VerificationDialog.open(shell, page, t); }, "primary"));
        if (t.status().isOpen()) buttons.getChildren().add(Ui.button("Cancel transaction", null, () -> { close(v); page.change(() -> shell.app().transactions().cancel(shell.session(), t.id()), "Transaction cancelled"); }, "danger"));
        v.getChildren().add(buttons);
        return v;
    }

    private static void close(Node inside) { inside.getScene().getWindow().hide(); }

    static Node staffDetails(TransactionDetails d, RiskThresholds borders) {
        Transaction t = d.transaction();
        VBox v = Ui.column(14, Ui.row(8, Ui.badge(t.status())), facts(t));
        if (t.riskScore() == null) v.getChildren().add(Ui.text(d.recommendedAction(), "muted"));
        else v.getChildren().addAll(new RiskLadder(t.riskScore(), t.riskCategory(), d.rules(), borders), RiskLadder.reasons(d.rules(), true), Ui.notice("info", d.recommendedAction()));
        v.setPrefWidth(560);
        return v;
    }
}
