package com.bankguard.controller;

import com.bankguard.dto.RuleResult;
import com.bankguard.dto.TransactionRequest;
import com.bankguard.exception.BankGuardException;
import com.bankguard.exception.ValidationException;
import com.bankguard.model.Account;
import com.bankguard.model.AccountStatus;
import com.bankguard.model.Beneficiary;
import com.bankguard.model.Transaction;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import com.bankguard.validation.Validator;
import com.bankguard.view.Async;
import com.bankguard.view.Dialogs;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** One form for deposit, withdrawal and transfer. The three pages differ only in the visible fields. */
final class PaymentController extends PageController {
    private final TransactionType type;
    private final ComboBox<Account> account = Ui.choice(List.of(), a -> Text.label(a.type()) + " " + a.number() + ", " + Money.format(a.balance()), null);
    private final ComboBox<Beneficiary> saved = Ui.choice(List.of(), b -> b == null ? "" : b.nickname() + ", " + b.accountNumber(), null);
    private final TextField receiver = Ui.digits(Ui.input("12 digits"), 12);
    private final TextField amount = Ui.input("0.00");
    private final TextField description = Ui.input("Optional");
    private final PasswordField pin = Ui.digits(Ui.secret("4 digits"), 4);
    private final ComboBox<String> device;
    private final ComboBox<String> location = Ui.choice(Simulated.LOCATIONS, s -> s, "Chennai");
    private final VBox messages = new VBox();
    private final VBox result = new VBox();
    private final Button submit;
    private boolean placeChosen;
    private String key = UUID.randomUUID().toString();

    PaymentController(ShellController shell, TransactionType type) {
        super(shell);
        this.type = type;
        device = Ui.choice(Simulated.DEVICES, s -> s, session.device());
        submit = Ui.button(switch (type) { case DEPOSIT -> "Deposit money"; case WITHDRAWAL -> "Withdraw money"; case TRANSFER -> "Check and send"; }, null, this::submit, "primary");
        saved.valueProperty().addListener((o, a, b) -> { if (b != null) receiver.setText(b.accountNumber()); });
        receiver.textProperty().addListener((o, a, b) -> { if (saved.getValue() != null && !saved.getValue().accountNumber().equals(b)) saved.setValue(null); });
    }

    @Override public Node view() {
        VBox form = Ui.card(null, messages, Ui.field(type == TransactionType.DEPOSIT ? "To account" : "From account", account));
        if (type == TransactionType.TRANSFER) form.getChildren().addAll(Ui.grid(200, Ui.field("Saved beneficiary", saved), Ui.field("Receiver account number", receiver)));
        form.getChildren().add(Ui.grid(200, Ui.field("Amount in ₹", amount), Ui.field("Description", description)));
        if (type != TransactionType.DEPOSIT) form.getChildren().addAll(Ui.field("Transaction PIN", pin),
                Ui.column(8, Ui.text("Simulated context", "strong"), Ui.text("BankGuard cannot see your real device or place. Choose them to try the fraud rules.", "muted", "small"), Ui.grid(200, Ui.field("Device", device), Ui.field("Location", location))));
        form.getChildren().add(Ui.row(10, submit));
        String hint = switch (type) {
            case DEPOSIT -> "Add simulated money to one of your accounts.";
            case WITHDRAWAL -> "Take simulated cash out. The fraud rules check each withdrawal first.";
            case TRANSFER -> "Send simulated money to another BankGuard account. The fraud rules check each transfer first.";
        };
        String name = switch (type) { case DEPOSIT -> "Deposit"; case WITHDRAWAL -> "Withdraw"; case TRANSFER -> "Transfer money"; };
        result.getChildren().setAll(explain());
        return page(title(name, hint), Ui.grid(400, form, result));
    }

    private Node explain() {
        if (type == TransactionType.DEPOSIT) return Ui.card("What happens", Ui.text("1.  The amount is checked."), Ui.text("2.  Your balance and the ledger are changed together."), Ui.text("3.  You get a receipt with a unique reference."));
        return Ui.card("What happens before money moves", Ui.text("1.  PIN, balance, minimum balance and limits are checked."), Ui.text("2.  Twelve fraud rules compare the payment with your normal behaviour."), Ui.text("3.  Normal payments are completed at once. Unusual ones need a code, a review, or are blocked."),
                Ui.text("While a payment waits, your balance does not change and no money is reserved.", "muted"));
    }

    @Override public void refresh() {
        load(() -> app.accounts().myAccounts(session), list -> {
            Account before = account.getValue();
            List<Account> usable = list.stream().filter(a -> a.status() == AccountStatus.ACTIVE || a.status() == AccountStatus.FROZEN).toList();
            account.getItems().setAll(usable);
            account.setValue(usable.stream().filter(a -> before != null && a.id() == before.id()).findFirst().orElse(usable.isEmpty() ? null : usable.getFirst()));
            submit.setDisable(usable.isEmpty());
            if (usable.isEmpty()) messages.getChildren().setAll(Ui.notice("info", "You have no usable account yet. The bank must approve your application first."));
        });
        if (type == TransactionType.TRANSFER) load(() -> app.accounts().beneficiaries(session, false), b -> {
            saved.getItems().setAll(b);
            saved.setPromptText(b.isEmpty() ? "None saved" : "Choose");
        });
        if (type == TransactionType.DEPOSIT || placeChosen) return;
        placeChosen = true;   // only the first time: later the choice of the customer stays
        load(() -> app.support().profile(session).city(), c -> { if (Simulated.LOCATIONS.contains(c)) location.setValue(c); });
    }

    private void submit() {
        messages.getChildren().clear();
        BigDecimal value;
        try {
            value = Money.parse(amount.getText());
            if (type == TransactionType.TRANSFER) Validator.accountNumber(receiver.getText());
            if (type != TransactionType.DEPOSIT && pin.getText().length() != 4) throw new ValidationException("Enter your 4-digit transaction PIN.");
        } catch (BankGuardException e) {
            messages.getChildren().setAll(Ui.notice("bad", e.getMessage()));
            return;
        }
        if (type != TransactionType.TRANSFER) { send(value); return; }
        submit.setDisable(true);
        String number = receiver.getText();
        run(() -> app.accounts().receiverName(session, number), name -> {
            submit.setDisable(false);
            if (Dialogs.confirm(shell.window(), "Send " + Money.format(value) + "?", "Receiver: " + name + ", account " + number + ". A completed transfer cannot be taken back.", "Send money")) send(value);
        });
    }

    private void send(BigDecimal value) {
        TransactionRequest q = new TransactionRequest(type, account.getValue().id(), receiver.getText(), value, Ui.chars(pin), description.getText(), device.getValue(), location.getValue(), key);
        submit.setDisable(true);
        submit.setText("Checking ...");
        run(() -> app.transactions().submit(session, q), d -> {
            finished();
            amount.clear();
            description.clear();
            pin.clear();
            show(d.transaction().id());
            refresh();
        });
    }

    private void finished() {
        key = UUID.randomUUID().toString();   // the next click is a new payment
        submit.setDisable(false);
        submit.setText(switch (type) { case DEPOSIT -> "Deposit money"; case WITHDRAWAL -> "Withdraw money"; case TRANSFER -> "Check and send"; });
    }

    /** Problems appear in the form and not only as a toast, so the customer can correct the input. */
    private <T> void run(Callable<T> work, Consumer<T> done) {
        shell.busy(1);
        Async.run(work, v -> { shell.busy(-1); done.accept(v); }, problem -> {
            shell.busy(-1);
            finished();
            pin.clear();
            messages.getChildren().setAll(Ui.notice("bad", problem));
        });
    }

    private void show(long id) {
        load(() -> app.transactions().details(session, id), d -> {
            Transaction t = d.transaction();
            String tone = t.status() == TransactionStatus.APPROVED ? "good" : t.status().isOpen() ? "warn" : "bad";
            String text = switch (t.status()) {
                case APPROVED -> "Completed.";
                case VERIFICATION_REQUIRED -> "This payment is unusual for you. Confirm it with a simulated code.";
                case PENDING_REVIEW -> "A fraud analyst checks this payment. No money was moved yet.";
                case BLOCKED -> "This payment was blocked for your safety. No money was moved.";
                default -> Text.label(t.status()) + ". No money was moved.";
            };
            VBox card = Ui.card(null, Ui.row(10, Ui.wide(Ui.text(Money.format(t.amount()), "big")), Ui.badge(t.status())), Ui.notice(tone, text), Ui.text(t.reference(), "strong"), TransactionTables.facts(t));
            if (!d.rules().isEmpty()) card.getChildren().add(Ui.text("What was unusual: " + d.rules().stream().map(RuleResult::ruleName).collect(Collectors.joining(", ")) + ".", "muted"));
            HBox buttons = Ui.row(8, Ui.button("Save receipt", "file", () -> export(() -> app.reports().receipt(session, app.transactions(), id), "Receipt " + t.reference(), false)));
            if (t.status() == TransactionStatus.VERIFICATION_REQUIRED) buttons.getChildren().add(0, Ui.button("Enter code", "lock", () -> VerificationDialog.open(shell, new Follow(id), t), "primary"));
            card.getChildren().add(buttons);
            result.getChildren().setAll(card);
        });
    }

    /** After the code dialog the receipt on this page is loaded again. */
    private final class Follow extends PageController {
        private final long id;
        Follow(long id) { super(PaymentController.this.shell); this.id = id; }
        @Override public Node view() { return result; }
        @Override public void refresh() { show(id); PaymentController.this.refresh(); }
        @Override protected <T> void load(Callable<T> work, Consumer<T> done) { PaymentController.this.load(work, done); }
    }
}
