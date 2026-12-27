package com.bankguard.controller;

import com.bankguard.model.Complaint;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

final class ComplaintsController extends PageController {
    private static final List<String> STATES = List.of("", "OPEN", "IN_PROGRESS", "RESOLVED");
    private final TextField text = Ui.input("Name, subject or reference");
    private final ComboBox<String> status = Ui.choice(STATES, s -> s.isEmpty() ? "All statuses" : Text.label(s), "");
    private final DataTable<Complaint> table = new DataTable<Complaint>("chat", "No complaints", "There is nothing to answer.")
            .column("Customer", 150, Complaint::customerName).column("Category", 150, c -> Text.label(c.category())).column("Subject", 260, Complaint::subject).column("Transaction", 140, c -> Text.orDash(c.reference())).time("Date", 165, Complaint::createdAt).badgeText("Status", 110, Complaint::status)
            .actions(100, c -> List.of(Ui.button(c.status().equals("RESOLVED") ? "Read" : "Answer", null, () -> open(c)))).onOpen(this::open);

    ComplaintsController(ShellController shell) {
        super(shell);
        text.setPrefWidth(280);
        text.setOnAction(e -> refresh());
        status.setOnAction(e -> refresh());
        table.setPrefHeight(560);
    }

    @Override public Node view() { return page(title("Complaints", null), Ui.row(8, text, status, Ui.button("Search", "search", this::refresh, "primary")), table); }

    @Override public void refresh() {
        String s = status.getValue().isEmpty() ? null : status.getValue();
        String t = text.getText();
        load(() -> app.support().complaints(session, s, t), table::rows);
    }

    private void open(Complaint c) {
        VBox v = Ui.column(12, Ui.facts("Customer", c.customerName(), "Date", Dates.format(c.createdAt()), "Transaction", c.reference()), Ui.text(c.message()));
        if (c.response() != null) v.getChildren().add(Ui.notice("info", "Last answer: " + c.response()));
        if (c.status().equals("RESOLVED")) { Dialogs.message(shell.window(), c.subject(), v); return; }
        TextArea answer = Ui.area("", 4);
        CheckBox done = new CheckBox("The complaint is resolved");
        done.setSelected(true);
        v.getChildren().addAll(Ui.field("Answer", answer), done);
        if (Dialogs.show(shell.window(), c.subject(), v, "Send answer", () -> app.support().answer(session, c.id(), done.isSelected(), answer.getText()))) {
            shell.toast("Answer sent", false);
            refresh();
        }
    }
}
