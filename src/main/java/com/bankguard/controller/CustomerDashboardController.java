package com.bankguard.controller;

import com.bankguard.dto.CustomerDashboard;
import com.bankguard.dto.NamedValue;
import com.bankguard.util.Money;
import com.bankguard.view.Charts;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

/** Overview of the customer. All numbers come from MySQL and reload after each transaction. */
final class CustomerDashboardController extends PageController implements ShellController.LivePage {
    private final VBox body = new VBox(18);

    CustomerDashboardController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("Welcome, " + session.name().split(" ")[0], null, Ui.button("Refresh", "refresh", this::refresh)), body); }

    @Override public void refresh() { load(() -> app.analytics().customer(session), this::show); }

    private void show(CustomerDashboard d) {
        VBox balance = Ui.column(10, Ui.text("Total balance", "muted"), Ui.text(Money.format(d.balance()), "hero-amount"),
                Ui.row(8, Ui.button("Transfer", "transfer", () -> shell.open("transfer"), "primary"), Ui.button("Deposit", "down", () -> shell.open("deposit")), Ui.button("Withdraw", "up", () -> shell.open("withdraw"))));
        balance.getStyleClass().add("balance");
        Pane numbers = Ui.grid(122, Ui.tile("Spent this month", Money.compact(d.monthlySpending()), null), Ui.tile("Total deposits", Money.compact(d.deposits()), null), Ui.tile("Total withdrawals", Money.compact(d.withdrawals()), null),
                Ui.tile("Beneficiaries", "" + d.beneficiaries(), null), Ui.tile("Waiting transactions", "" + d.pending(), null), Ui.tile("Fraud alerts", "" + d.fraudAlerts(), null), Ui.tile("Unread messages", "" + d.unread(), null));
        List<NamedValue> trend = d.transactionTrend().stream().map(v -> new NamedValue(Charts.month(v.name()), v.value())).toList();
        VBox recent = Ui.card("Recent transactions", TransactionTables.customer(shell, true).rows(d.recent()).show(Math.max(3, d.recent().size())));
        body.getChildren().setAll(balance, numbers,
                Ui.grid(310, Ui.card("Income and expenses", Charts.pairs(d.incomeExpenses(), "Income", "Expenses", true, "Income and expenses of each month")), Ui.card("Where your money went (6 months)", Charts.ranking(d.spending(), true)), Ui.card("Transactions per month", Charts.bars(trend, false, "Number of transactions of each month"))),
                recent);
        if (d.pending() > 0) body.getChildren().add(1, Ui.notice("warn", d.pending() + " transactions wait for a code or a review. No money was moved for them yet. Open Transactions to continue."));
    }
}
