package com.bankguard.view;

import com.bankguard.exception.BankGuardException;
import com.bankguard.validation.Validator;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** Dialog windows in the style of the application. */
public final class Dialogs {
    private Dialogs() { }

    /** @param validate throws a BankGuardException if the input is wrong. The dialog then stays open and shows the text. */
    public static boolean show(Window owner, String title, Node content, String yes, Runnable validate) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(owner);
        d.setTitle("BankGuard");
        d.setHeaderText(null);
        d.setGraphic(null);
        Label error = Ui.text("", "error-text");
        error.setManaged(false);
        VBox box = new VBox(14, Ui.text(title, "card-title"), content, error);
        box.setPrefWidth(460);
        box.setMinHeight(Region.USE_PREF_SIZE);
        DialogPane pane = d.getDialogPane();
        pane.setContent(box);
        ButtonType ok = new ButtonType(yes, ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().add(ok);
        if (validate != null) pane.getButtonTypes().add(new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE));
        if (owner != null && owner.getScene() != null) {
            pane.getStylesheets().setAll(owner.getScene().getStylesheets());
            if (owner.getScene().getRoot().getStyleClass().contains("dark")) pane.getStyleClass().add("dark");
        }
        pane.getStyleClass().add("root");
        Button okButton = (Button) pane.lookupButton(ok);
        okButton.getStyleClass().add("primary");
        if (validate != null) okButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try {
                validate.run();
            } catch (BankGuardException problem) {
                error.setText(problem.getMessage());
                error.setManaged(true);
                pane.getScene().getWindow().sizeToScene();
                e.consume();
            }
        });
        return d.showAndWait().filter(b -> b == ok).isPresent();
    }

    public static boolean confirm(Window owner, String title, String question, String yes) { return show(owner, title, Ui.text(question), yes, () -> { }); }

    public static void message(Window owner, String title, Node content) { show(owner, title, content, "Close", null); }

    /** Asks for a text such as a reason. Empty if the user cancels. */
    public static Optional<String> ask(Window owner, String title, String hint, String label, String yes, int min, int max) {
        TextArea input = Ui.area("", 3);
        boolean ok = show(owner, title, new VBox(12, Ui.text(hint, "muted"), Ui.field(label, input)), yes, () -> Validator.text(input.getText(), label, min, max));
        return ok ? Optional.of(input.getText().strip()) : Optional.empty();
    }
}
