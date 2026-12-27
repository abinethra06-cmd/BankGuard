package com.bankguard.controller;

import com.bankguard.config.AppContext;
import com.bankguard.config.DemoMode;
import com.bankguard.view.Async;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.util.Arrays;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Controller of login.fxml. */
public final class LoginController {
    @FXML private TextField email;
    @FXML private PasswordField password;
    @FXML private ComboBox<String> device;
    @FXML private Button submit;
    @FXML private VBox messages;
    @FXML private VBox demoBox;
    private final AppContext app;
    private final Navigator navigator;
    private final String startMessage;

    LoginController(AppContext app, Navigator navigator, String startMessage) {
        this.app = app;
        this.navigator = navigator;
        this.startMessage = startMessage;
    }

    @FXML private void initialize() {
        device.getItems().setAll(Simulated.DEVICES);
        device.setValue(Simulated.DEVICES.getFirst());
        if (startMessage != null) messages.getChildren().setAll(Ui.notice("info", startMessage));
        demoBox.setVisible(navigator.demo());
        demoBox.setManaged(navigator.demo());
        HBox buttons = Ui.row(8);
        for (DemoMode d : DemoMode.values()) buttons.getChildren().add(Ui.button(d.label(), null, () -> {
            email.setText(d.email());
            password.setText(DemoMode.PASSWORD);
            login();
        }, "compact"));
        demoBox.getChildren().setAll(Ui.text("Demo mode: log in as", "strong", "small"), buttons, Ui.text("Password " + DemoMode.PASSWORD + ", transaction PIN " + DemoMode.PIN, "muted", "small"));
    }

    @FXML private void login() {
        submit.setDisable(true);
        submit.setText("Checking ...");
        String mail = email.getText();
        char[] secret = Ui.chars(password);
        String chosen = device.getValue();
        Async.run(() -> app.auth().login(mail, secret, chosen), session -> {
            Arrays.fill(secret, ' ');
            navigator.openShell(session);
        }, problem -> {
            password.clear();
            submit.setDisable(false);
            submit.setText("Log in");
            messages.getChildren().setAll(Ui.notice("bad", problem));
        });
    }

    @FXML private void register() { navigator.register(); }
    @FXML private void back() { navigator.welcome(); }

    @FXML private void unlock() {
        TextField mail = Ui.input("name@example.com");
        mail.setText(email.getText());
        TextArea reason = Ui.area("What happened?", 3);
        boolean sent = Dialogs.show(navigator.window(), "Ask the bank to unlock your login", Ui.column(12, Ui.field("Email", mail), Ui.field("Reason", reason)), "Send request", () -> app.support().requestLoginUnlock(mail.getText(), reason.getText()));
        if (sent) messages.getChildren().setAll(Ui.notice("info", "If this login exists and is locked, the bank has received your request."));
    }
}
