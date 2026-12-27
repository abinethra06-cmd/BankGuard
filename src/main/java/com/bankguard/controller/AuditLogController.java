package com.bankguard.controller;

import com.bankguard.model.AuditEntry;
import com.bankguard.model.Role;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Dialogs;
import com.bankguard.view.PagedTable;
import com.bankguard.view.Ui;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Read-only view of the audit log. */
final class AuditLogController extends PageController {
    private final TextField text = Ui.input("Action, name or details");
    private final ComboBox<Optional<Role>> role = Ui.filter("All roles", Role.values());
    private final ComboBox<String> result = Ui.choice(List.of("", "SUCCESS", "FAILURE"), s -> s.isEmpty() ? "All results" : Text.label(s), "");
    private final DatePicker from = Ui.date("From date", null);
    private final DatePicker to = Ui.date("To date", null);
    private final PagedTable<AuditEntry> table;
    private record Query(String text, String role, String result, LocalDate from, LocalDate to) { }
    private Query query = new Query("", null, null, null, null);

    AuditLogController(ShellController shell) {
        super(shell);
        DataTable<AuditEntry> t = new DataTable<AuditEntry>("history", "No entries found", "Change the filter to see more.")
                .time("Time", 165, AuditEntry::createdAt).column("User ID", 65, true, AuditEntry::userId, String::valueOf).column("Who", 140, a -> a.userName() == null ? "System" : a.userName()).column("Role", 90, a -> Text.label(a.role())).column("Action", 200, a -> Text.label(a.action()))
                .column("Object", 140, a -> a.entityType() == null ? "–" : Text.label(a.entityType()) + " " + Text.orDash(a.entityId())).badgeText("Result", 90, AuditEntry::result).column("Details", 280, a -> Text.orDash(a.details()));
        t.onOpen(a -> Dialogs.message(shell.window(), Text.label(a.action()), Ui.facts("Time", Dates.format(a.createdAt()), "User", a.userName() == null ? "System" : a.userName() + " (" + a.userId() + ")", "Role", Text.label(a.role()), "Object", Text.label(a.entityType()) + " " + Text.orDash(a.entityId()), "Result", Text.label(a.result()), "Details", a.details())));
        table = new PagedTable<>(t, p -> app.admin().auditLog(session, query.text(), query.role(), query.result(), query.from(), query.to(), p, PagedTable.size()), m -> shell.toast(m, true));
        VBox.setVgrow(table, Priority.ALWAYS);
        text.setPrefWidth(240);
        text.setOnAction(e -> find());
    }

    @Override public Node view() {
        FlowPane bar = new FlowPane(8, 8, text, role, result, from, to, Ui.button("Search", "search", this::find, "primary"));
        return page(title("Audit log", "Important actions of all users. Entries cannot be changed or deleted."), bar, table);
    }

    @Override public void refresh() { table.reload(); }

    private void find() {
        query = new Query(text.getText(), role.getValue().map(Role::name).orElse(null), result.getValue().isEmpty() ? null : result.getValue(), from.getValue(), to.getValue());
        table.open(0);
    }
}
