package com.bankguard.controller;

import com.bankguard.config.AppConfig;
import com.bankguard.model.Account;
import com.bankguard.model.Role;
import com.bankguard.report.ReportData;
import com.bankguard.report.ReportType;
import com.bankguard.util.Text;
import com.bankguard.view.DataTable;
import com.bankguard.view.Ui;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Report page of all three roles. The list shows only the reports that the role may create. */
final class ReportsController extends PageController {
    private final ComboBox<ReportType> type;
    private final ComboBox<Account> own = Ui.choice(List.of(), a -> Text.label(a.type()) + " " + a.number(), null);
    private final TextField number = Ui.digits(Ui.input("12 digits"), 12);
    private final DatePicker from = Ui.date("From", LocalDate.now(AppConfig.ZONE).minusMonths(3));
    private final DatePicker to = Ui.date("To", LocalDate.now(AppConfig.ZONE));
    private final VBox form = new VBox(14);
    private final VBox preview = new VBox();

    ReportsController(ShellController shell) {
        super(shell);
        type = Ui.choice(ReportType.forRole(session.role()), ReportType::title, ReportType.forRole(session.role()).getFirst());
        type.setOnAction(e -> {
            boolean oneDate = type.getValue() == ReportType.DAILY || type.getValue() == ReportType.MONTHLY;
            from.setValue(LocalDate.now(AppConfig.ZONE).minusMonths(oneDate ? 0 : 3));
            build();
        });
    }

    private boolean customer() { return session.role() == Role.CUSTOMER; }

    @Override public Node view() {
        build();
        preview.getChildren().setAll(Ui.empty("file", "No preview yet", "Choose a report and press Preview."));
        VBox card = Ui.card(null, form, Ui.row(8, Ui.button("Preview", "search", this::preview), Ui.button("Save as PDF", "file", () -> save(false), "primary"), Ui.button("Save as CSV", "list", () -> save(true))));
        return page(title(customer() ? "Statements" : "Reports", "Reports are created from the current data and saved where you choose."), card, preview);
    }

    @Override public void refresh() {
        if (customer()) load(() -> app.accounts().myAccounts(session), a -> { own.getItems().setAll(a); if (own.getValue() == null && !a.isEmpty()) own.setValue(a.getFirst()); });
    }

    private void build() {
        ReportType t = type.getValue();
        List<Node> fields = new ArrayList<>(List.of(Ui.field("Report", type)));
        if (t.needsAccount()) fields.add(customer() ? Ui.field("Account", own) : Ui.field("Account number", number));
        if (t == ReportType.DAILY) fields.add(Ui.field("Day", from));
        else if (t == ReportType.MONTHLY) fields.add(Ui.field("Any day of the month", from));
        else if (t != ReportType.ADMIN_SUMMARY) fields.addAll(List.of(Ui.field("From", from), Ui.field("To", to)));
        form.getChildren().setAll(Ui.grid(210, fields.toArray(Node[]::new)));
    }

    private Callable<ReportData> source() {
        ReportType t = type.getValue();
        String account = customer() ? own.getValue() == null ? null : own.getValue().number() : number.getText();
        LocalDate a = from.getValue();
        LocalDate b = t == ReportType.DAILY || t == ReportType.MONTHLY ? a : to.getValue();
        return () -> app.reports().create(session, t, account, a, b);
    }

    private void save(boolean csv) { export(source(), "BankGuard " + type.getValue().title(), csv); }

    private void preview() {
        load(source(), d -> {
            DataTable<List<String>> table = new DataTable<>("list", "No entries", "There is nothing for this selection.");
            for (int i = 0; i < d.columns().size(); i++) {
                int n = i;
                ReportData.Column c = d.columns().get(i);
                table.column(c.name(), c.width() * 80, c.right(), r -> r.get(n), v -> v);
            }
            int shown = Math.min(100, d.rows().size());
            VBox card = Ui.card(d.title(), Ui.grid(150, d.summary().stream().map(s -> Ui.tile(s[0], s[1], null)).toArray(Node[]::new)), Ui.text(shown < d.rows().size() ? "The preview shows the first " + shown + " of " + d.rows().size() + " rows." : d.rows().size() + " rows", "muted"), table.rows(d.rows().subList(0, shown)).show(Math.max(4, Math.min(shown, 12))));
            preview.getChildren().setAll(card);
        });
    }
}
