package com.bankguard.controller;

import com.bankguard.dto.TransactionDetails;
import com.bankguard.dto.TransactionFilter;
import com.bankguard.fraud.scoring.RiskThresholds;
import com.bankguard.model.RuleConfig;
import com.bankguard.model.Transaction;
import com.bankguard.util.Text;
import com.bankguard.view.RiskLadder;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Explains the score of any checked transaction: all twelve rules, also those that were not triggered. */
final class RiskAnalysisController extends PageController {
    private final Long id;
    private final TextField reference = Ui.input("Reference, for example BG-...");
    private final VBox body = new VBox(16);

    RiskAnalysisController(ShellController shell, Long id) {
        super(shell);
        this.id = id;
        reference.setPrefWidth(280);
        reference.setOnAction(e -> find());
    }

    @Override public Node view() { return page(title("Risk score analysis", "Enter a reference, or choose Analyse in the list of suspicious transactions."), Ui.row(8, reference, Ui.button("Analyse", "chart", this::find, "primary")), body); }

    @Override public void refresh() {
        if (id != null) { show(id); return; }
        // Without a choice, start with the newest high-risk transaction.
        load(() -> app.transactions().all(session, new TransactionFilter(null, null, null, null, null, null, null, null, TransactionFilter.Sort.RISK), 0, 1).rows(), rows -> {
            if (rows.isEmpty()) body.getChildren().setAll(Ui.card(null, Ui.empty("chart", "No checked transactions", "Scores appear after the first withdrawal or transfer.")));
            else show(rows.getFirst().id());
        });
    }

    private void find() {
        String r = reference.getText().strip();
        load(() -> app.transactions().all(session, new TransactionFilter(r, null, null, null, null, null, null, null, TransactionFilter.Sort.RISK), 0, 1).rows(), rows -> {
            if (r.isEmpty() || rows.isEmpty()) shell.toast("No transaction was found for this reference.", true);
            else show(rows.getFirst().id());
        });
    }

    private record Loaded(TransactionDetails details, RiskThresholds borders, List<RuleConfig> rules) { }

    private void show(long transaction) {
        load(() -> new Loaded(app.transactions().details(session, transaction), app.investigations().thresholds(session), app.investigations().rules(session)), x -> {
            Transaction t = x.details().transaction();
            if (t.riskScore() == null) { body.getChildren().setAll(Ui.card(t.reference(), Ui.text("Deposits and failed transactions are not checked by the fraud engine.", "muted"))); return; }
            VBox result = Ui.card(t.reference(), new RiskLadder(t.riskScore(), t.riskCategory(), x.details().rules(), x.borders()), Ui.facts("Final status", Text.label(t.status()), "Recommended action", x.details().recommendedAction()), Ui.text("Explanation", "strong"), Ui.text(t.explanation()));
            body.getChildren().setAll(Ui.grid(400, result, Ui.card("Transaction", TransactionTables.facts(t))), Ui.card("All rules for this transaction", RiskLadder.reasons(x.details().rules(), false)));
        });
    }
}
