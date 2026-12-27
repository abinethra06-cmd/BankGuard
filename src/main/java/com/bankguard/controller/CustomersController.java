package com.bankguard.controller;

import com.bankguard.model.Account;
import com.bankguard.model.Customer;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.PagedTable;
import com.bankguard.view.Ui;
import java.time.Instant;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class CustomersController extends PageController {
    private static final List<String> STATES = List.of("", "ACTIVE", "INACTIVE", "LOCKED");
    private final TextField text = Ui.input("Name, email, phone, city or customer ID");
    private final ComboBox<String> state = Ui.choice(STATES, s -> s.isEmpty() ? "All logins" : Text.label(s), "");
    private final PagedTable<Customer> table;
    private String search = "";
    private String chosen;

    CustomersController(ShellController shell) {
        super(shell);
        DataTable<Customer> t = new DataTable<Customer>("people", "No customers found", "Try another search text.")
                .column("Customer ID", 110, Customer::code).column("Name", 160, Customer::fullName).column("Email", 220, Customer::email).column("Phone", 105, Customer::phone).badgeText("Login", 90, CustomersController::login)
                .actions(80, c -> List.of(Ui.button("Open", null, () -> show(c)))).column("City", 105, Customer::city).column("Accounts", 80, true, Customer::accountCount, String::valueOf).time("Joined", 168, Customer::createdAt).onOpen(this::show);
        table = new PagedTable<>(t, p -> app.admin().customers(session, search, chosen, p, PagedTable.size()), m -> shell.toast(m, true));
        VBox.setVgrow(table, Priority.ALWAYS);
        text.setPrefWidth(320);
        text.setOnAction(e -> find());
        state.setOnAction(e -> find());
    }

    private static String login(Customer c) { return !c.active() ? "INACTIVE" : c.lockedUntil() != null && c.lockedUntil().isAfter(Instant.now()) ? "LOCKED" : "ACTIVE"; }

    @Override public Node view() { return page(title("Customers", null), Ui.row(8, text, state, Ui.button("Search", "search", this::find, "primary")), table); }

    @Override public void refresh() { table.reload(); }

    private void find() {
        search = text.getText();
        chosen = state.getValue().isEmpty() ? null : state.getValue();
        table.open(0);
    }

    private void show(Customer c) {
        load(() -> app.admin().accountsOf(session, c.id()), accounts -> {
            DataTable<Account> t = new DataTable<Account>("bank", "No accounts", "").column("Number", 120, Account::number).column("Type", 80, a -> Text.label(a.type())).money("Balance", 120, Account::balance).badge("Status", 90, Account::status).rows(accounts).show(Math.max(2, accounts.size()));
            Button toggle = Ui.button(c.active() ? "Deactivate login" : "Activate login", null, () -> { }, c.active() ? "danger" : "primary");
            VBox v = Ui.column(14, Ui.facts("Customer ID", c.code(), "Email", c.email(), "Phone", c.phone(), "Date of birth", Dates.format(c.dateOfBirth()), "Address", c.address() + ", " + c.city(), "Joined", Dates.format(c.createdAt()), "Login", Text.label(login(c))), t, toggle);
            v.setPrefWidth(520);
            toggle.setOnAction(e -> {
                toggle.getScene().getWindow().hide();
                if (Dialogs.confirm(shell.window(), (c.active() ? "Deactivate" : "Activate") + " the login of " + c.fullName() + "?", c.active() ? "The customer can no longer log in or send money. Accounts and history stay." : "The customer can log in again.", c.active() ? "Deactivate" : "Activate"))
                    change(() -> app.admin().setLoginActive(session, c.id(), !c.active()), "Login updated");
            });
            Dialogs.message(shell.window(), c.fullName(), v);
        });
    }
}
