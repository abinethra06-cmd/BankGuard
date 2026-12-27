package com.bankguard.controller;

import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

final class MyAccountsController extends PageController {
    private final VBox list = new VBox(14);

    MyAccountsController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("My accounts", "Balances, limits and status of your accounts.", Ui.button("Open another account", "add", this::open, "primary")), list); }

    @Override public void refresh() { load(() -> app.accounts().myAccounts(session), a -> list.getChildren().setAll(Ui.grid(360, a.stream().map(this::card).toArray(Node[]::new)))); }

    private Node card(Account a) {
        HBox head = Ui.row(8, Ui.wide(Ui.text(Text.label(a.type()) + " account", "card-title")), Ui.badge(a.status()));
        VBox v = Ui.card(null, head, Ui.text(Money.format(a.balance()), "big"),
                Ui.facts("Account number", a.number(), "Available", Money.format(a.available()), "Minimum balance", Money.format(a.minimumBalance()), "Opened", Dates.format(a.createdAt())));
        if (a.status() == AccountStatus.PENDING) v.getChildren().add(Ui.notice("info", "The bank checks your application."));
        if (a.statusReason() != null) v.getChildren().add(Ui.notice(a.status() == AccountStatus.FROZEN ? "warn" : "info", "Reason: " + a.statusReason()));
        HBox buttons = Ui.row(8, Ui.button("Copy number", null, () -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(a.number());
            Clipboard.getSystemClipboard().setContent(c);
            shell.toast("Account number copied", false);
        }, "compact"));
        if (a.status() == AccountStatus.FROZEN) buttons.getChildren().add(Ui.button("Request unlocking", "lock", () -> unlock(a), "primary", "compact"));
        v.getChildren().add(buttons);
        return v;
    }

    private void unlock(Account a) {
        Dialogs.ask(shell.window(), "Request unlocking", "The bank reads your reason and decides.", "Reason", "Send request", 10, 500)
                .ifPresent(r -> change(() -> app.support().requestAccountUnlock(session, a.id(), r), "Request sent"));
    }

    private void open() {
        ComboBox<AccountType> type = Ui.choice(List.of(AccountType.values()), Text::label, AccountType.SAVINGS);
        if (Dialogs.show(shell.window(), "Open another account", Ui.column(12, Ui.field("Account type", type), Ui.text("An administrator must approve the account before you can use it.", "muted")), "Send application", () -> { }))
            change(() -> app.accounts().openAccount(session, type.getValue()), "Application sent");
    }
}
