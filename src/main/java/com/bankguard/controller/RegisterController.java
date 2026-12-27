package com.bankguard.controller;

import com.bankguard.config.AppContext;
import com.bankguard.dto.RegistrationRequest;
import com.bankguard.model.AccountType;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import com.bankguard.view.Async;
import com.bankguard.view.Ui;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Registration form with a live check of the password rules. */
final class RegisterController {
    private final AppContext app;
    private final Navigator navigator;
    private final TextField name = Ui.input("As in your documents");
    private final TextField email = Ui.input("name@example.com");
    private final TextField phone = Ui.input("10-digit mobile number");
    private final DatePicker born = Ui.date("DD-MM-YYYY", null);
    private final TextField address = Ui.input("House number and street");
    private final TextField city = Ui.input("City");
    private final ComboBox<AccountType> type = Ui.choice(List.of(AccountType.values()), Text::label, AccountType.SAVINGS);
    private final PasswordField password = Ui.secret("");
    private final PasswordField again = Ui.secret("");
    private final PasswordField pin = Ui.digits(Ui.secret("4 digits"), 4);
    private final Label strength = Ui.text("", "small", "muted");
    private final VBox messages = new VBox();
    private final Button submit = Ui.button("Open account", null, this::submit, "primary");

    RegisterController(AppContext app, Navigator navigator) {
        this.app = app;
        this.navigator = navigator;
    }

    Node view() {
        password.textProperty().addListener((o, a, b) -> showStrength());
        showStrength();
        VBox card = Ui.card(null, Ui.text("Open an account", "page-title"), Ui.text("Use invented data. This is an educational simulation.", "muted"), messages,
                Ui.grid(230, Ui.field("Full name", name), Ui.field("Date of birth", born), Ui.field("Email", email), Ui.field("Phone", phone), Ui.field("Address", address), Ui.field("City", city), Ui.field("Account type", type), Ui.field("Transaction PIN", pin), Ui.field("Password", password), Ui.field("Repeat password", again)),
                strength, Ui.row(10, submit, Ui.button("Back", null, navigator::welcome, "flat")));
        card.setMaxWidth(640);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane holder = new StackPane(card);
        holder.setPadding(new Insets(28));
        ScrollPane s = Ui.scroll(holder);
        s.setFitToHeight(true);
        StackPane page = new StackPane(s);
        page.getStyleClass().add("start");
        return page;
    }

    private void showStrength() {
        List<String> missing = Validator.passwordProblems(Ui.chars(password));
        strength.setText(missing.isEmpty() ? "The password is strong enough." : "The password still needs: " + String.join(", ", missing) + ".");
        strength.getStyleClass().remove("good-text");
        if (missing.isEmpty()) strength.getStyleClass().add("good-text");
    }

    private void submit() {
        RegistrationRequest q = new RegistrationRequest(name.getText(), email.getText(), phone.getText(), born.getValue(), address.getText(), city.getText(), type.getValue(), Ui.chars(password), Ui.chars(again), Ui.chars(pin));
        submit.setDisable(true);
        Async.run(() -> app.auth().register(q), customer -> navigator.login("Welcome, " + customer.fullName() + ". Your customer ID is " + customer.code() + ". Log in now. The bank still has to approve your account."), problem -> {
            submit.setDisable(false);
            messages.getChildren().setAll(Ui.notice("bad", problem));
        });
    }
}
