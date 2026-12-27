package com.bankguard.controller;

import com.bankguard.model.Complaint;
import com.bankguard.service.SupportService;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import com.bankguard.view.Ui;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

final class SupportController extends PageController {
    private final ComboBox<String> category = Ui.choice(SupportService.COMPLAINT_TYPES, Text::label, SupportService.COMPLAINT_TYPES.getFirst());
    private final TextField subject = Ui.input("Short title");
    private final TextArea message = Ui.area("Tell us what we can do better.", 5);
    private final VBox list = new VBox(12);

    SupportController(ShellController shell) { super(shell); }

    @Override public Node view() {
        VBox form = Ui.card("New complaint", Ui.field("Category", category), Ui.field("Subject", subject), Ui.field("Message", message), Ui.row(8, Ui.button("Send complaint", "chat", this::send, "primary")));
        return page(title("Complaints", "Write to the bank and read the answers."), Ui.grid(400, form, list));
    }

    @Override public void refresh() {
        load(() -> app.support().myComplaints(session), all -> {
            list.getChildren().clear();
            if (all.isEmpty()) list.getChildren().add(Ui.card(null, Ui.empty("chat", "No complaints", "Your messages and our answers appear here.")));
            for (Complaint c : all) {
                VBox card = Ui.card(null, Ui.row(8, Ui.wide(Ui.text(c.subject(), "card-title")), Ui.badge(c.status())), Ui.text(Text.label(c.category()) + ", " + Dates.format(c.createdAt()), "muted", "small"), Ui.text(c.message()));
                if (c.response() != null) card.getChildren().add(Ui.notice("info", "Answer: " + c.response()));
                list.getChildren().add(card);
            }
        });
    }

    private void send() {
        String k = category.getValue(), s = subject.getText(), m = message.getText();
        change(() -> app.support().complain(session, k, s, m), "Complaint sent", () -> { subject.clear(); message.clear(); refresh(); });
    }
}
