package com.bankguard.controller;

import com.bankguard.view.Ui;
import javafx.scene.Node;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

/** Password change for all roles. */
class PasswordController extends PageController {
    private final PasswordField current = Ui.secret("");
    private final PasswordField next = Ui.secret("");
    private final PasswordField again = Ui.secret("");

    PasswordController(ShellController shell) { super(shell); }

    @Override public Node view() { return page(title("My password", "Use at least 8 characters with capital and small letters, a number and a special character."), Ui.grid(420, passwordCard())); }

    protected VBox passwordCard() {
        return Ui.card("Change password", Ui.field("Current password", current), Ui.field("New password", next), Ui.field("Repeat new password", again), Ui.row(8, Ui.button("Change password", "lock", this::changePassword, "primary")));
    }

    private void changePassword() {
        char[] a = Ui.chars(current), b = Ui.chars(next), c = Ui.chars(again);
        change(() -> app.auth().changePassword(session, a, b, c), "Password changed", () -> { current.clear(); next.clear(); again.clear(); });
    }
}
