package com.bankguard.view;

import com.bankguard.util.Dates;
import com.bankguard.util.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;

/** Table with typed columns. A click on a header sorts by the real value, not by the shown text. */
public final class DataTable<T> extends TableView<T> {
    private final List<Double> wantedWidths = new ArrayList<>();

    public DataTable(String emptyIcon, String emptyTitle, String emptyHint) {
        setPlaceholder(Ui.empty(emptyIcon, emptyTitle, emptyHint));
        setMinHeight(180);
        widthProperty().addListener((o, a, w) -> share(w.doubleValue() - 18));
    }

    /** Gives free space to all columns in proportion to their wanted width. If there is not enough space, the table scrolls sideways. */
    private void share(double available) {
        double wanted = wantedWidths.stream().mapToDouble(Double::doubleValue).sum();
        double factor = Math.max(1, available / wanted);
        for (int i = 0; i < wantedWidths.size(); i++) getColumns().get(i).setPrefWidth(Math.floor(wantedWidths.get(i) * factor));
    }

    public DataTable<T> column(String name, double width, Function<T, String> value) { return column(name, width, false, value, v -> v); }

    /** Method overloading: a column with its own type, alignment and format. */
    public <V extends Comparable<? super V>> DataTable<T> column(String name, double width, boolean right, Function<T, V> value, Function<V, String> format) {
        TableColumn<T, V> c = create(name, width, value);
        if (right) c.getStyleClass().add("right");
        c.setCellFactory(x -> new TableCell<>() {
            {
                if (right) getStyleClass().add("right");
                setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            }

            @Override protected void updateItem(V v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty || v == null ? null : format.apply(v));
                Tooltip.uninstall(this, getTooltip());
                setTooltip(!empty && v != null && getText().length() * 7.2 > getWidth() ? new Tooltip(getText()) : null);
            }
        });
        return this;
    }

    public DataTable<T> money(String name, double width, Function<T, BigDecimal> value) { return column(name, width, true, value, Money::format); }
    public DataTable<T> time(String name, double width, Function<T, Instant> value) { return column(name, width, false, value, Dates::format); }

    public <E extends Enum<E>> DataTable<T> badge(String name, double width, Function<T, E> value) {
        TableColumn<T, E> c = create(name, width, value);
        c.setCellFactory(x -> new TableCell<>() {
            @Override protected void updateItem(E v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || v == null ? null : Ui.badge(v));
            }
        });
        return this;
    }

    public DataTable<T> badgeText(String name, double width, Function<T, String> value) {
        TableColumn<T, String> c = create(name, width, value);
        c.setCellFactory(x -> new TableCell<>() {
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || v == null ? null : Ui.badge(v));
            }
        });
        return this;
    }

    /** Buttons for one row. */
    public DataTable<T> actions(double width, Function<T, List<Button>> buttons) {
        TableColumn<T, T> c = new TableColumn<>("");
        c.setSortable(false);
        c.setMinWidth(width);
        wantedWidths.add(width);
        c.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue()));
        c.setCellFactory(x -> new TableCell<>() {
            @Override protected void updateItem(T v, boolean empty) {
                super.updateItem(v, empty);
                if (empty || v == null) { setGraphic(null); return; }
                List<Button> b = buttons.apply(v);
                b.forEach(k -> k.getStyleClass().add("compact"));
                HBox h = Ui.row(6, b.toArray(Node[]::new));
                h.setAlignment(Pos.CENTER_RIGHT);
                setGraphic(h);
            }
        });
        getColumns().add(c);
        return this;
    }

    /** Double click or Enter opens a row. */
    public DataTable<T> onOpen(Consumer<T> action) {
        setRowFactory(t -> {
            TableRow<T> r = new TableRow<>();
            r.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && !r.isEmpty()) action.accept(r.getItem()); });
            return r;
        });
        addEventHandler(KeyEvent.KEY_PRESSED, e -> { if (e.getCode() == KeyCode.ENTER && getSelectionModel().getSelectedItem() != null) action.accept(getSelectionModel().getSelectedItem()); });
        return this;
    }

    public DataTable<T> rows(List<T> rows) {
        getItems().setAll(rows);
        sort();
        return this;
    }

    /** Fixed height for short lists on dashboards. */
    public DataTable<T> show(int rows) {
        setPrefHeight(rows * 43 + 42);
        setMinHeight(rows * 43 + 42);
        return this;
    }

    private <V> TableColumn<T, V> create(String name, double width, Function<T, V> value) {
        TableColumn<T, V> c = new TableColumn<>(name);
        c.setPrefWidth(width);
        c.setMinWidth(40);
        wantedWidths.add(width);
        c.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(value.apply(d.getValue())));
        getColumns().add(c);
        return c;
    }
}
