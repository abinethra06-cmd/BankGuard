package com.bankguard.controller;

import com.bankguard.model.Beneficiary;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;

final class BeneficiariesController extends PageController {
    private final CheckBox removed = new CheckBox("Show removed beneficiaries");
    private final DataTable<Beneficiary> table = new DataTable<Beneficiary>("people", "No beneficiaries yet", "Add a person whom you pay often.")
            .column("Nickname", 150, Beneficiary::nickname).column("Account holder", 170, Beneficiary::holderName).column("Account number", 140, Beneficiary::accountNumber)
            .time("Added", 170, Beneficiary::createdAt).time("Removed", 170, Beneficiary::removedAt)
            .actions(110, b -> b.active() ? List.of(Ui.button("Remove", null, () -> remove(b), "danger")) : List.of());

    BeneficiariesController(ShellController shell) {
        super(shell);
        removed.setOnAction(e -> refresh());
    }

    @Override public Node view() {
        return page(title("Beneficiaries", "High transfers to a beneficiary who was added in the last 24 hours are checked more strictly.", Ui.button("Add beneficiary", "add", this::add, "primary")), removed, table);
    }

    @Override public void refresh() { load(() -> app.accounts().beneficiaries(session, removed.isSelected()), table::rows); }

    private void add() {
        TextField number = Ui.digits(Ui.input("12 digits"), 12);
        TextField name = Ui.input("For example: Flat rent");
        if (Dialogs.show(shell.window(), "Add beneficiary", Ui.column(12, Ui.field("Account number", number), Ui.field("Nickname", name)), "Add", () -> app.accounts().addBeneficiary(session, number.getText(), name.getText()))) {
            shell.toast("Beneficiary added", false);
            refresh();
        }
    }

    private void remove(Beneficiary b) {
        if (Dialogs.confirm(shell.window(), "Remove " + b.nickname() + "?", "Earlier transfers stay in your history.", "Remove")) change(() -> app.accounts().removeBeneficiary(session, b.id()), "Beneficiary removed");
    }
}
