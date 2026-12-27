package com.bankguard.controller;

import com.bankguard.dto.AdminDashboard;
import com.bankguard.dto.NamedValue;
import com.bankguard.model.AuditEntry;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.Charts;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

final class AdminDashboardController extends PageController implements ShellController.LivePage {
    private final VBox body = new VBox(18);

    AdminDashboardController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("Bank overview", null, Ui.button("Refresh", "refresh", this::refresh)), body); }

    @Override public void refresh() { load(() -> app.analytics().admin(session), this::show); }

    static DataTable<AuditEntry> log() {
        return new DataTable<AuditEntry>("history", "No entries", "Nothing has happened yet.").time("Time", 165, AuditEntry::createdAt).column("Who", 130, a -> a.userName() == null ? "System" : a.userName()).column("Action", 200, a -> Text.label(a.action())).badgeText("Result", 90, AuditEntry::result);
    }

    private void show(AdminDashboard d) {
        Pane numbers = Ui.grid(200, Ui.tile("Customers", "" + d.customers(), null), Ui.tile("Bank accounts", "" + d.accounts(), d.activeAccounts() + " active, " + d.frozenAccounts() + " frozen"), Ui.tile("Account applications", "" + d.pendingAccounts(), "wait for approval"),
                Ui.tile("Transactions", "" + d.transactions(), null), Ui.tile("Approved value", Money.compact(d.value()), null), Ui.tile("Successful", "" + d.successful(), null), Ui.tile("Failed", "" + d.failed(), null), Ui.tile("Waiting", "" + d.pending(), "for code or review"));
        List<NamedValue> volume = d.volume().stream().map(v -> new NamedValue(Charts.month(v.name()), v.value())).toList();
        List<NamedValue> joined = d.registrations().stream().map(v -> new NamedValue(Charts.month(v.name()), v.value())).toList();
        List<NamedValue> status = d.accountStatus().stream().map(v -> new NamedValue(Text.label(v.name()), v.value())).toList();
        body.getChildren().setAll(numbers,
                Ui.grid(400, Ui.card("Approved value per month", Charts.bars(volume, true, "Approved transaction value of each month")), Ui.card("Deposits and withdrawals", Charts.pairs(d.depositsWithdrawals(), "Deposits", "Withdrawals", true, "Deposits and withdrawals of each month")),
                        Ui.card("New customers per month", Charts.bars(joined, false, "New customers of each month")), Ui.card("Accounts by status", Charts.ranking(status, false))),
                Ui.grid(440, Ui.card("Last administrator actions", log().rows(d.recentAdmin()).show(8)), Ui.card("Last system activities", log().rows(d.recentAll()).show(8))));
    }
}
