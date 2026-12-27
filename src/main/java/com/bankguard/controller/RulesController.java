package com.bankguard.controller;

import com.bankguard.model.RuleConfig;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

/** Weight, threshold, time window and switch of each fraud rule. */
final class RulesController extends PageController {
    private final VBox list = new VBox(12);

    RulesController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("Fraud rules", "The weights of all triggered rules are added. Changes work for the next transaction and are written to the audit log."), list); }

    @Override public void refresh() { load(() -> app.investigations().rules(session), all -> list.getChildren().setAll(Ui.grid(430, all.stream().map(this::card).toArray(Node[]::new)))); }

    private Node card(RuleConfig r) {
        CheckBox on = new CheckBox("Active");
        on.setSelected(r.enabled());
        TextField weight = Ui.digits(Ui.input(""), 3);
        weight.setText("" + r.weight());
        TextField threshold = Ui.input("");
        threshold.setText(r.threshold().stripTrailingZeros().toPlainString());
        TextField window = Ui.digits(Ui.input(""), 6);
        window.setText("" + r.windowMinutes());
        Pane fields = r.windowMinutes() == 0 ? Ui.grid(120, Ui.field("Points", weight), Ui.field(r.thresholdLabel(), threshold)) : Ui.grid(100, Ui.field("Points", weight), Ui.field(r.thresholdLabel(), threshold), Ui.field("Window in minutes", window));
        Button save = Ui.button("Save", "check", () -> {
            if (weight.getText().isBlank() || window.getText().isBlank() || !threshold.getText().strip().matches("\\d{1,8}(\\.\\d{1,2})?")) { shell.toast("Fill in all fields with numbers.", true); return; }
            int w = Integer.parseInt(weight.getText()), m = Integer.parseInt(window.getText());
            BigDecimal t = new BigDecimal(threshold.getText().strip());
            boolean active = on.isSelected();
            change(() -> app.investigations().updateRule(session, r.id(), w, t, m, active), "Rule saved");
        }, "compact");
        return Ui.card(null, Ui.row(8, Ui.wide(Ui.text(r.name(), "card-title")), on), Ui.text(r.description(), "muted"), fields, Ui.row(8, Ui.wide(Ui.text(r.id(), "muted", "small")), save));
    }
}
