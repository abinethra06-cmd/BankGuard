package com.bankguard.controller;

import com.bankguard.dto.TransactionFilter;
import com.bankguard.model.RiskCategory;
import com.bankguard.model.TransactionStatus;
import com.bankguard.model.TransactionType;
import com.bankguard.util.Money;
import com.bankguard.view.Ui;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;

/** Search and filter fields above a transaction table. */
final class TransactionFilterBar extends FlowPane {
    private final TextField text = Ui.input("Reference, name or description");
    private final ComboBox<Optional<TransactionType>> type = Ui.filter("All types", TransactionType.values());
    private final ComboBox<Optional<TransactionStatus>> status = Ui.filter("All statuses", TransactionStatus.values());
    private final ComboBox<Optional<RiskCategory>> category = Ui.filter("All risks", RiskCategory.values());
    private final DatePicker from = Ui.date("From date", null);
    private final DatePicker to = Ui.date("To date", null);
    private final TextField least = Ui.input("Min ₹");
    private final TextField most = Ui.input("Max ₹");
    private final ComboBox<TransactionFilter.Sort> sort;

    TransactionFilterBar(boolean withRisk, Runnable search) {
        super(8, 8);
        sort = Ui.choice(Arrays.stream(TransactionFilter.Sort.values()).filter(s -> withRisk || s != TransactionFilter.Sort.RISK).toList(), Object::toString, TransactionFilter.Sort.NEWEST);
        text.setPrefWidth(230);
        least.setPrefWidth(90);
        most.setPrefWidth(90);
        getChildren().addAll(text, type, status);
        if (withRisk) getChildren().add(category);
        getChildren().addAll(from, to, least, most, sort, Ui.button("Search", "search", search, "primary"), Ui.button("Clear", null, () -> { clear(); search.run(); }, "flat"));
        text.setOnAction(e -> search.run());
        least.setOnAction(e -> search.run());
        most.setOnAction(e -> search.run());
    }

    private void clear() {
        text.clear();
        type.getSelectionModel().selectFirst();
        status.getSelectionModel().selectFirst();
        category.getSelectionModel().selectFirst();
        from.setValue(null);
        to.setValue(null);
        least.clear();
        most.clear();
        sort.getSelectionModel().selectFirst();
    }

    private static BigDecimal amount(TextField f) { return f.getText().isBlank() ? null : Money.parse(f.getText()); }

    TransactionFilter filter() {
        return new TransactionFilter(text.getText(), type.getValue().orElse(null), status.getValue().orElse(null), category.getValue().orElse(null), from.getValue(), to.getValue(), amount(least), amount(most), sort.getValue());
    }
}
