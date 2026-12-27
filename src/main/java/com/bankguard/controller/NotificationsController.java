package com.bankguard.controller;

import com.bankguard.model.Notification;
import com.bankguard.util.Dates;
import com.bankguard.util.Text;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

final class NotificationsController extends PageController implements ShellController.LivePage {
    private static final List<String> CATEGORIES = List.of("", "TRANSACTION", "FRAUD", "ACCOUNT", "SECURITY", "SUPPORT");
    private final ComboBox<String> category = Ui.choice(CATEGORIES, c -> c.isEmpty() ? "All categories" : Text.label(c), "");
    private final CheckBox unread = new CheckBox("Only unread");
    private final VBox list = new VBox(8);

    NotificationsController(ShellController shell) {
        super(shell);
        category.setOnAction(e -> refresh());
        unread.setOnAction(e -> refresh());
    }

    @Override public Node view() { return page(title("Notifications", null, Ui.button("Mark all as read", "check", () -> change(() -> app.support().markAllRead(session), "All messages are read"))), Ui.row(14, category, unread), list); }

    @Override public void refresh() {
        String c = category.getValue().isEmpty() ? null : category.getValue();
        boolean only = unread.isSelected();
        load(() -> app.support().notifications(session, c, only), all -> list.getChildren().setAll(all.isEmpty() ? List.of(Ui.card(null, Ui.empty("bell", "No messages", "News about your accounts and transactions appear here."))) : all.stream().limit(100).map(this::item).toList()));
    }

    private Node item(Notification n) {
        Region dot = new Region();
        dot.getStyleClass().add("unread-dot");
        dot.setVisible(!n.read());
        VBox text = Ui.column(2, Ui.row(8, Ui.text(n.title(), n.read() ? "text" : "strong"), Ui.text(Text.label(n.category()), "badge", "neutral")), Ui.text(n.message(), "muted"), Ui.text(Dates.format(n.createdAt()), "muted", "small"));
        HBox h = Ui.row(12, dot, Ui.wide(text));
        if (!n.read()) h.getChildren().add(Ui.button("Mark as read", null, () -> load(() -> { app.support().markRead(session, n.id()); return true; }, x -> refresh()), "compact"));
        h.getStyleClass().addAll("card", "tile");
        return h;
    }
}
