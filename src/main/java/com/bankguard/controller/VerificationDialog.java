package com.bankguard.controller;

import com.bankguard.dto.TransactionDetails;
import com.bankguard.model.Transaction;
import com.bankguard.util.Money;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Simulated verification for medium risk. The code is shown on the screen, because the project sends no SMS. */
final class VerificationDialog {
    private VerificationDialog() { }

    static void open(ShellController shell, PageController page, Transaction t) {
        page.load(() -> shell.app().transactions().issueCode(shell.session(), t.id()), code -> {
            TextField input = Ui.digits(Ui.input("6-digit code"), 6);
            TransactionDetails[] done = new TransactionDetails[1];
            VBox sms = Ui.column(4, Ui.text("Simulated SMS", "muted", "small"), Ui.text(code, "code"), Ui.text("A real bank would send this code to your phone. It is valid for a few minutes.", "muted", "small"));
            sms.getStyleClass().add("panel");
            boolean ok = Dialogs.show(shell.window(), "Confirm " + Money.format(t.amount()), Ui.column(14, Ui.text("This payment looks unusual for you. Enter the code to confirm that you ordered it."), sms, Ui.field("Code", input)), "Confirm payment",
                    () -> done[0] = shell.app().transactions().confirm(shell.session(), t.id(), input.getText()));
            if (ok) shell.toast("Payment " + done[0].transaction().reference() + " completed", false);
            page.refresh();
        });
    }
}
