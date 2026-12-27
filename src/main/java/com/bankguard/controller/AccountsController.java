package com.bankguard.controller;

import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.AccountType;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.PagedTable;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Account approval, account management and frozen accounts: the same table with another start filter. */
final class AccountsController extends PageController {
    private final AccountStatus fixed;
    private final TextField text = Ui.input("Name, account number or customer ID");
    private final ComboBox<Optional<AccountStatus>> status = Ui.filter("All statuses", AccountStatus.values());
    private final ComboBox<Optional<AccountType>> type = Ui.filter("All types", AccountType.values());
    private final PagedTable<Account> table;
    private String search = "";
    private AccountStatus wantedStatus;
    private AccountType wantedType;

    AccountsController(ShellController shell, AccountStatus fixed) {
        super(shell);
        this.fixed = fixed;
        this.wantedStatus = fixed;
        DataTable<Account> t = new DataTable<Account>("bank", fixed == AccountStatus.PENDING ? "Nothing to approve" : "No accounts found", fixed == AccountStatus.PENDING ? "New applications appear here." : "Change the filter to see more.")
                .column("Account number", 125, Account::number).column("Owner", 150, Account::ownerName).column("Type", 80, a -> Text.label(a.type())).money("Balance", 120, Account::balance).money("Minimum", 105, Account::minimumBalance)
                .badge("Status", 95, Account::status).actions(250, this::buttons).time("Opened", 168, Account::createdAt).column("Reason", 220, a -> Text.orDash(a.statusReason()));
        table = new PagedTable<>(t, p -> app.accounts().search(session, search, wantedStatus, wantedType, p, PagedTable.size()), m -> shell.toast(m, true));
        VBox.setVgrow(table, Priority.ALWAYS);
        text.setPrefWidth(280);
        text.setOnAction(e -> find());
        status.setOnAction(e -> find());
        type.setOnAction(e -> find());
    }

    @Override public Node view() {
        String name = fixed == AccountStatus.PENDING ? "Account approvals" : fixed == AccountStatus.FROZEN ? "Frozen accounts" : "Accounts";
        HBox bar = Ui.row(8, text, type, Ui.button("Search", "search", this::find, "primary"));
        if (fixed == null) bar.getChildren().add(1, status);
        return page(title(name, fixed == AccountStatus.PENDING ? "Check the customer and approve or reject the application." : null), bar, table);
    }

    @Override public void refresh() { table.reload(); }

    private void find() {
        search = text.getText();
        wantedStatus = fixed != null ? fixed : status.getValue().orElse(null);
        wantedType = type.getValue().orElse(null);
        table.open(0);
    }

    private List<Button> buttons(Account a) {
        return switch (a.status()) {
            case PENDING -> List.of(Ui.button("Approve", null, () -> set(a, AccountStatus.ACTIVE, "Approve"), "primary"), Ui.button("Reject", null, () -> set(a, AccountStatus.REJECTED, "Reject"), "danger"));
            case ACTIVE -> List.of(Ui.button("Minimum", null, () -> minimum(a)), Ui.button("Freeze", null, () -> set(a, AccountStatus.FROZEN, "Freeze"), "danger"), Ui.button("Deactivate", null, () -> set(a, AccountStatus.INACTIVE, "Deactivate"), "danger"));
            case FROZEN -> List.of(Ui.button("Unfreeze", null, () -> set(a, AccountStatus.ACTIVE, "Unfreeze"), "primary"), Ui.button("Deactivate", null, () -> set(a, AccountStatus.INACTIVE, "Deactivate"), "danger"));
            case INACTIVE -> List.of(Ui.button("Activate", null, () -> set(a, AccountStatus.ACTIVE, "Activate"), "primary"));
            case REJECTED -> List.of();
        };
    }

    private void set(Account a, AccountStatus target, String verb) {
        String who = "Account " + a.number() + " of " + a.ownerName();
        if (target == AccountStatus.ACTIVE) {
            if (Dialogs.confirm(shell.window(), verb + " this account?", who, verb)) change(() -> app.accounts().changeStatus(session, a.id(), target, null), "Account updated");
        } else {
            Dialogs.ask(shell.window(), verb + " this account?", who + ". The customer sees the reason.", "Reason", verb, 5, 250).ifPresent(r -> change(() -> app.accounts().changeStatus(session, a.id(), target, r), "Account updated"));
        }
    }

    private void minimum(Account a) {
        TextField f = Ui.input("0.00");
        f.setText(a.minimumBalance().toPlainString());
        if (Dialogs.show(shell.window(), "Minimum balance", Ui.column(12, Ui.text("Account " + a.number() + " of " + a.ownerName(), "muted"), Ui.field("Minimum balance in ₹", f)), "Save",
                () -> app.accounts().setMinimumBalance(session, a.id(), f.getText().strip().matches("0+(\\.0+)?") ? BigDecimal.ZERO : Money.parse(f.getText())))) {
            shell.toast("Minimum balance saved", false);
            refresh();
        }
    }
}
