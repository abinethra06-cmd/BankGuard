package com.bankguard.controller;

import com.bankguard.model.Setting;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Transaction limits or system settings. Each value has an allowed range, which the service checks. */
final class SettingsController extends PageController {
    private final boolean limits;
    private final Map<String, TextField> fields = new LinkedHashMap<>();
    private final VBox body = new VBox(14);

    SettingsController(ShellController shell, boolean limits) {
        super(shell);
        this.limits = limits;
    }

    @Override public Node view() { return page(title(limits ? "Transaction limits" : "System settings", "Changes work at once and are written to the audit log."), body); }

    @Override public void refresh() {
        load(() -> app.admin().settings(session), all -> {
            fields.clear();
            body.getChildren().clear();
            if (limits) body.getChildren().add(group("Limits and minimum balances", all, "LIMITS"));
            else body.getChildren().addAll(Ui.grid(400, group("Risk categories", all, "RISK"), group("Security", all, "SECURITY")));
            body.getChildren().add(Ui.row(8, Ui.button("Save changes", "check", this::save, "primary"), Ui.button("Undo", null, this::refresh, "flat")));
        });
    }

    private VBox group(String name, List<Setting> all, String category) {
        List<Node> inputs = new ArrayList<>();
        for (Setting s : all) {
            if (!s.category().equals(category)) continue;
            TextField f = Ui.input("");
            f.setText(s.value().stripTrailingZeros().toPlainString());
            fields.put(s.key(), f);
            inputs.add(Ui.column(3, Ui.field(s.label(), f), Ui.text("From " + s.min().stripTrailingZeros().toPlainString() + " to " + s.max().stripTrailingZeros().toPlainString(), "muted", "small")));
        }
        return Ui.card(name, Ui.grid(300, inputs.toArray(Node[]::new)));
    }

    private void save() {
        Map<String, BigDecimal> changes = new HashMap<>();
        for (Map.Entry<String, TextField> e : fields.entrySet()) {
            String t = e.getValue().getText().replace(",", "").strip();
            if (!t.matches("\\d{1,12}(\\.\\d{1,2})?")) {
                shell.toast("Enter numbers only, without letters or signs.", true);
                e.getValue().requestFocus();
                return;
            }
            changes.put(e.getKey(), new BigDecimal(t));
        }
        if (Dialogs.confirm(shell.window(), "Save the settings?", "They change how new transactions and logins are checked.", "Save")) change(() -> app.admin().updateSettings(session, changes), "Settings saved");
    }
}
