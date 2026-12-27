package com.bankguard.controller;

import com.bankguard.dto.AlertFilter;
import com.bankguard.dto.CustomerPattern;
import com.bankguard.dto.TransactionDetails;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.AlertStatus;
import com.bankguard.model.FraudAlert;
import com.bankguard.model.InvestigationRecord;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.Charts;
import com.bankguard.view.Dialogs;
import com.bankguard.view.RiskLadder;
import com.bankguard.view.Ui;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** One case: facts, risk scale, habits of the customer, notes and the steps up to the result. */
final class InvestigationController extends PageController {
    private Long id;
    private final VBox body = new VBox(16);
    private final TextArea note = Ui.area("What did you check?", 3);

    InvestigationController(ShellController shell, Long id) {
        super(shell);
        this.id = id;
    }

    @Override public Node view() { return page(title("Investigation", "Check the facts, write notes and decide.", Ui.button("Back to the queue", null, () -> shell.open("queue"))), body); }

    private record Case(FraudAlert alert, TransactionDetails details, List<InvestigationRecord> steps, CustomerPattern pattern, RiskThresholds borders) { }

    @Override public void refresh() {
        load(() -> {
            if (id == null) id = app.investigations().queue(session, AlertFilter.none()).stream().filter(a -> a.assignedTo() != null && a.assignedTo() == session.userId()).map(FraudAlert::id).findFirst().orElse(null);
            if (id == null) return Optional.<Case>empty();
            FraudAlert a = app.investigations().alert(session, id);
            return Optional.of(new Case(a, app.transactions().details(session, a.transactionId()), app.investigations().steps(session, id), app.investigations().pattern(session, a.customerId()), app.investigations().thresholds(session)));
        }, c -> {
            if (c.isPresent()) show(c.get());
            else body.getChildren().setAll(Ui.card(null, Ui.empty("search", "You have no open case", "Take a case from the investigation queue."), Ui.row(0, Ui.grow(), Ui.button("Open the queue", "warning", () -> shell.open("queue"), "primary"), Ui.grow())));
        });
    }

    private void show(Case c) {
        FraudAlert a = c.alert();
        Transaction t = c.details().transaction();
        HBox status = Ui.row(8, Ui.wide(Ui.text(a.reference() + " of " + a.customerName() + " (" + a.customerCode() + ")", "card-title")), Ui.badge(a.status()));
        if (a.outcome() != null && a.outcome() != a.status()) status.getChildren().add(Ui.badge(a.outcome()));
        VBox head = Ui.card(null, status, steps(a), actions(a, t));
        VBox risk = Ui.card("Risk score", t.riskScore() == null ? Ui.text("The fraud engine did not check this transaction.", "muted") : new RiskLadder(t.riskScore(), t.riskCategory(), c.details().rules(), c.borders()), RiskLadder.reasons(c.details().rules(), true));
        VBox facts = Ui.card("Transaction", Ui.row(8, Ui.badge(t.status())), TransactionTables.facts(t), Ui.facts("Alert source", a.source().equals("ENGINE") ? "Fraud engine" : "Report of the customer", "Analyst", a.analystName()));
        CustomerPattern p = c.pattern();
        VBox habits = Ui.card("Normal behaviour of the customer", Ui.facts("Payments", "" + p.transactions(), "Average", Money.format(p.averageAmount()), "Largest", Money.format(p.largestAmount()), "Alerts", p.alerts() + ", confirmed fraud: " + p.confirmedFraud()),
                Ui.text("Places (simulated)", "strong"), Charts.ranking(p.locations(), false), Ui.text("Time of day", "strong"), Charts.ranking(p.hours(), false));
        VBox history = Ui.card("Notes and steps");
        if (c.steps().isEmpty()) history.getChildren().add(Ui.text("Nothing was written yet.", "muted"));
        for (InvestigationRecord r : c.steps()) history.getChildren().add(Ui.column(1, Ui.text(Text.label(r.action()), "strong"), Ui.text(r.analystName() + ", " + Dates.format(r.createdAt()), "muted", "small"), r.note() == null ? new Region() : Ui.text(r.note())));
        if (mine(a) && a.status() != AlertStatus.RESOLVED) history.getChildren().addAll(Ui.field("New note", note), Ui.row(8, Ui.button("Add note", "add", () -> { String n = note.getText(); change(() -> app.investigations().addNote(session, id, n), "Note added", () -> { note.clear(); refresh(); }); })));
        body.getChildren().setAll(head, Ui.grid(400, risk, facts, history, habits));
    }

    private boolean mine(FraudAlert a) { return a.assignedTo() != null && a.assignedTo() == session.userId(); }

    /** The lifecycle as a line of steps. */
    private static Node steps(FraudAlert a) {
        List<String> names = List.of("Open", "Assigned", "Under investigation", a.outcome() == null ? "Result" : Text.label(a.outcome()), "Resolved");
        int at = switch (a.status()) { case OPEN -> 0; case ASSIGNED -> 1; case UNDER_INVESTIGATION -> 2; case CONFIRMED_FRAUD, FALSE_POSITIVE -> 3; case RESOLVED -> 4; };
        FlowPane h = new FlowPane(6, 6);
        for (int i = 0; i < names.size(); i++) h.getChildren().add(Ui.text((i + 1) + "  " + names.get(i), "badge", i < at ? "good" : i == at ? "info" : "neutral"));
        return h;
    }

    private Node actions(FraudAlert a, Transaction t) {
        HBox h = Ui.row(8);
        boolean waiting = t.status() == TransactionStatus.PENDING_REVIEW;
        if (a.status() == AlertStatus.OPEN) return add(h, Ui.button("Take this case", "check", () -> change(() -> app.investigations().take(session, id), "The case is yours"), "primary"));
        if (a.status() == AlertStatus.RESOLVED) return add(h, Ui.text("This case is closed.", "muted"));
        if (!mine(a)) return add(h, Ui.text("Only " + a.analystName() + " can work on this case.", "muted"));
        if (a.status() == AlertStatus.ASSIGNED) return add(h, Ui.button("Start investigation", "search", () -> change(() -> app.investigations().start(session, id), "Investigation started"), "primary"));
        if (a.status() == AlertStatus.UNDER_INVESTIGATION && waiting) return add(h, Ui.button("Approve transaction", "check", () -> decide(t, true), "primary"), Ui.button("Reject transaction", "block", () -> decide(t, false), "danger"), Ui.text("Decide about the money first, then about the case.", "muted"));
        if (a.status() == AlertStatus.UNDER_INVESTIGATION) return add(h, Ui.button("Confirm fraud", "warning", () -> conclude(true), "danger"), Ui.button("False positive", "check", () -> conclude(false), "primary"));
        return add(h, Ui.button("Close the case", "check", () -> Dialogs.ask(shell.window(), "Close the case", "Write a short summary. A closed case cannot be opened again.", "Summary", "Close the case", 5, 1000).ifPresent(n -> change(() -> app.investigations().resolve(session, id, n), "Case closed")), "primary"));
    }

    private static HBox add(HBox h, Node... nodes) {
        h.getChildren().addAll(nodes);
        return h;
    }

    private void decide(Transaction t, boolean approve) {
        Dialogs.ask(shell.window(), (approve ? "Approve " : "Reject ") + Money.format(t.amount()) + "?", approve ? "The money moves now, if the balance and the limits still allow it." : "No money moves. The customer gets a message.", "Reason", approve ? "Approve" : "Reject", 5, 1000)
                .ifPresent(r -> { load(() -> { app.transactions().decide(session, t.id(), approve, r); return true; }, x -> { shell.toast("Decision saved", false); refresh(); }); });
    }

    private void conclude(boolean fraud) {
        Dialogs.ask(shell.window(), fraud ? "Confirm fraud?" : "Mark as false positive?", "The customer gets a message with the result.", "Reason", fraud ? "Confirm fraud" : "False positive", 5, 1000).ifPresent(r -> change(() -> app.investigations().conclude(session, id, fraud, r), "Result saved"));
    }
}
