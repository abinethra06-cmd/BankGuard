package com.bankguard.controller;

import com.bankguard.model.UnlockRequest;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;

final class UnlockRequestsController extends PageController {
    private final CheckBox open = new CheckBox("Only open requests");
    private final DataTable<UnlockRequest> table = new DataTable<UnlockRequest>("lock", "No requests", "Requests for locked logins and frozen accounts appear here.")
            .column("Customer", 150, UnlockRequest::userName).column("For", 90, r -> Text.label(r.type())).column("Account", 130, r -> Text.orDash(r.accountNumber())).column("Reason", 330, UnlockRequest::reason).time("Date", 165, UnlockRequest::createdAt).badgeText("Status", 100, UnlockRequest::status)
            .actions(170, r -> r.status().equals("PENDING") ? List.of(Ui.button("Approve", null, () -> decide(r, true), "primary"), Ui.button("Reject", null, () -> decide(r, false), "danger")) : List.of());

    UnlockRequestsController(ShellController shell) {
        super(shell);
        open.setOnAction(e -> refresh());
        table.setPrefHeight(560);
    }

    @Override public Node view() { return page(title("Unlock requests", "Approve to open a locked login or a frozen account."), open, table); }

    @Override public void refresh() {
        String s = open.isSelected() ? "PENDING" : null;
        load(() -> app.support().unlockRequests(session, s), table::rows);
    }

    private void decide(UnlockRequest r, boolean approve) {
        if (Dialogs.confirm(shell.window(), (approve ? "Approve" : "Reject") + " this request?", r.userName() + ": " + r.reason(), approve ? "Approve" : "Reject")) change(() -> app.support().decideUnlock(session, r.id(), approve), "Request decided");
    }
}
