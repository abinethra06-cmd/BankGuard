package com.bankguard.controller;

import com.bankguard.exception.BankGuardException;
import com.bankguard.exception.ValidationException;
import com.bankguard.fraud.engine.FraudAssessment;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.SimulationRecord;
import com.bankguard.simulation.Scenario;
import com.bankguard.simulation.SimulationInput;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.RiskLadder;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Fraud Simulation Laboratory: change one value and see how the real rules react. No account is touched. */
final class SimulationController extends PageController {
    private final ComboBox<Scenario> scenario = Ui.choice(List.of(Scenario.values()), Scenario::title, Scenario.COMBINED);
    private final Label hint = Ui.text("", "muted");
    private final TextField amount = Ui.input("");
    private final TextField frequency = Ui.digits(Ui.input(""), 2);
    private final ComboBox<String> location = Ui.choice(Simulated.LOCATIONS, s -> s, "Chennai");
    private final ComboBox<String> device = Ui.choice(Simulated.DEVICES, s -> s, "Personal laptop");
    private final CheckBox known = new CheckBox("The device was used before");
    private final TextField beneficiaryAge = Ui.digits(Ui.input("empty: not saved"), 5);
    private final TextField time = Ui.input("HH:MM");
    private final TextField failed = Ui.digits(Ui.input(""), 2);
    private final TextField receiverAlerts = Ui.digits(Ui.input(""), 2);
    private final TextField deposit = Ui.input("0");
    private final TextField nearLimit = Ui.digits(Ui.input(""), 1);
    private final VBox result = new VBox(14);
    private final DataTable<SimulationRecord> history = new DataTable<SimulationRecord>("lab", "No runs yet", "Each run is saved here, separate from real transactions.")
            .time("Time", 165, SimulationRecord::createdAt).column("Scenario", 220, SimulationRecord::scenario).money("Amount", 110, SimulationRecord::amount).column("Score", 60, true, SimulationRecord::score, String::valueOf).badge("Category", 95, SimulationRecord::category).column("Triggered rules", 420, SimulationRecord::rules);

    SimulationController(ShellController shell) {
        super(shell);
        scenario.setOnAction(e -> fill());
        fill();
    }

    @Override public Node view() {
        VBox form = Ui.card("Input", Ui.field("Scenario", scenario), hint, Ui.grid(165, Ui.field("Amount in ₹", amount), Ui.field("Time", time), Ui.field("Earlier payments in 10 minutes", frequency), Ui.field("Beneficiary age in hours", beneficiaryAge), Ui.field("Location", location), Ui.field("Device", device),
                Ui.field("Failed logins", failed), Ui.field("Fraud alerts of the receiver", receiverAlerts), Ui.field("Deposit 45 minutes ago in ₹", deposit), Ui.field("Earlier amounts near the limit", nearLimit)), known,
                Ui.row(8, Ui.button("Run simulation", "lab", () -> run(true), "primary"), Ui.button("Compare with a normal payment", "transfer", this::compare)));
        result.getChildren().setAll(Ui.card("Result", Ui.empty("lab", "Ready", "Choose a scenario, change any value and run it.")));
        return page(title("Fraud Simulation Lab", "Uses the same rules and weights as real transactions, with an invented customer."), Ui.notice("info", "Simulated data only. The lab never reads or changes real accounts, balances or transactions."), Ui.grid(430, form, result),
                Ui.card(null, Ui.row(8, Ui.wide(Ui.text("Earlier runs", "card-title")), Ui.button("Delete my runs", null, this::reset, "danger", "compact")), history.show(6)));
    }

    @Override public void refresh() { load(() -> app.simulation().history(session), history::rows); }

    private void fill() {
        SimulationInput in = scenario.getValue().input();
        hint.setText(scenario.getValue().hint());
        amount.setText(in.amount().toPlainString());
        frequency.setText("" + in.transactionsLast10Minutes());
        location.setValue(in.location());
        device.setValue(in.device());
        known.setSelected(in.deviceKnown());
        beneficiaryAge.setText(in.beneficiaryAgeHours() == null ? "" : "" + in.beneficiaryAgeHours());
        time.setText(in.time().toString());
        failed.setText("" + in.failedLogins());
        receiverAlerts.setText("" + in.receiverAlerts());
        deposit.setText(in.recentDeposit().toPlainString());
        nearLimit.setText("" + in.amountsBelowLimit());
    }

    private static int number(TextField f) { return f.getText().isBlank() ? 0 : Integer.parseInt(f.getText()); }

    private SimulationInput read() {
        LocalTime t;
        try {
            t = LocalTime.parse(time.getText().strip().length() == 4 ? "0" + time.getText().strip() : time.getText().strip());
        } catch (java.time.format.DateTimeParseException e) {
            throw new ValidationException("Enter the time as HH:MM, for example 14:30.");
        }
        String d = deposit.getText().replace(",", "").strip();
        BigDecimal earlier = d.isEmpty() || d.matches("0+(\\.0+)?") ? BigDecimal.ZERO : Money.parse(d);
        return new SimulationInput(scenario.getValue().title(), Money.parse(amount.getText()), number(frequency), location.getValue(), device.getValue(), known.isSelected(), beneficiaryAge.getText().isBlank() ? null : (Integer) Integer.parseInt(beneficiaryAge.getText()), t, number(failed), number(receiverAlerts), earlier, number(nearLimit));
    }

    private record Loaded(FraudAssessment first, FraudAssessment second, RiskThresholds borders) { }

    private void run(boolean save) {
        withInput(in -> load(() -> new Loaded(app.simulation().run(session, in, save), null, app.investigations().thresholds(session)), x -> {
            result.getChildren().setAll(card("Result", x.first(), x.borders(), true));
            refresh();
        }));
    }

    private void compare() {
        withInput(in -> load(() -> new Loaded(app.simulation().run(session, Scenario.NORMAL.input(), false), app.simulation().run(session, in, true), app.investigations().thresholds(session)), x -> {
            result.getChildren().setAll(card("Normal payment", x.first(), x.borders(), true), card("Your scenario", x.second(), x.borders(), true));
            refresh();
        }));
    }

    private void withInput(Consumer<SimulationInput> next) {
        try {
            next.accept(read());
        } catch (BankGuardException e) {
            shell.toast(e.getMessage(), true);
        }
    }

    private static Node card(String name, FraudAssessment a, RiskThresholds borders, boolean onlyTriggered) {
        return Ui.card(name, new RiskLadder(a.score(), a.category(), a.results(), borders), Ui.facts("Decision", Text.label(a.decision()), "Action", a.recommendedAction()), RiskLadder.reasons(a.results(), onlyTriggered));
    }

    private void reset() {
        if (Dialogs.confirm(shell.window(), "Delete your simulation runs?", "Only the list of this page is deleted. Real transactions are not touched.", "Delete")) {
            result.getChildren().setAll(Ui.card("Result", Ui.empty("lab", "Ready", "Choose a scenario, change any value and run it.")));
            scenario.setValue(Scenario.NORMAL);
            change(() -> app.simulation().reset(session), "Simulation data deleted");
        }
    }
}
