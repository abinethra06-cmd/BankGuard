package com.bankguard.controller;

import com.bankguard.util.Dates;
import com.bankguard.view.Ui;
import javafx.scene.Node;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** Profile, password and PIN of a customer. */
final class ProfileController extends PasswordController {
    private final TextField phone = Ui.input("");
    private final TextField address = Ui.input("");
    private final TextField city = Ui.input("");
    private final VBox facts = new VBox();
    private final PasswordField password = Ui.secret("");
    private final PasswordField pin = Ui.digits(Ui.secret("4 digits"), 4);
    private final PasswordField pinAgain = Ui.digits(Ui.secret("4 digits"), 4);

    ProfileController(ShellController shell) { super(shell); }

    @Override public Node view() {
        VBox profile = Ui.card("Profile", facts, Ui.field("Phone", phone), Ui.field("Address", address), Ui.field("City", city), Ui.row(8, Ui.button("Save profile", "check", this::save, "primary")));
        VBox pinCard = Ui.card("Change transaction PIN", Ui.field("Password", password), Ui.field("New PIN", pin), Ui.field("Repeat new PIN", pinAgain), Ui.row(8, Ui.button("Change PIN", "lock", this::changePin, "primary")));
        return page(title("Profile and settings", null), Ui.grid(400, profile, Ui.column(14, passwordCard(), pinCard)));
    }

    @Override public void refresh() {
        load(() -> app.support().profile(session), c -> {
            facts.getChildren().setAll(Ui.facts("Name", c.fullName(), "Customer ID", c.code(), "Email", c.email(), "Date of birth", Dates.format(c.dateOfBirth()), "Customer since", Dates.format(c.createdAt())));
            phone.setText(c.phone());
            address.setText(c.address());
            city.setText(c.city());
        });
    }

    private void save() {
        String p = phone.getText(), a = address.getText(), c = city.getText();
        change(() -> app.support().updateProfile(session, p, a, c), "Profile saved");
    }

    private void changePin() {
        char[] a = Ui.chars(password), b = Ui.chars(pin), c = Ui.chars(pinAgain);
        change(() -> app.auth().changePin(session, a, b, c), "PIN changed", () -> { password.clear(); pin.clear(); pinAgain.clear(); });
    }
}
