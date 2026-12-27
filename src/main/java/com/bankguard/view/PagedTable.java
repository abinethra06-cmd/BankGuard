package com.bankguard.view;

import com.bankguard.dto.Page;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** A table that loads one page at a time from MySQL. It uses a JavaFX Service, which can be started again for each page. */
public final class PagedTable<T> extends VBox {
    private static final int SIZE = 25;
    private final DataTable<T> table;
    private final Label info = Ui.text("", "muted", "small");
    private final Button back = Ui.button("Previous", null, () -> open(number() - 1), "compact");
    private final Button next = Ui.button("Next", null, () -> open(number() + 1), "compact");
    private final ProgressIndicator progress = new ProgressIndicator();
    private int requested;
    private Page<T> current;
    private final Service<Page<T>> loader;

    public PagedTable(DataTable<T> table, IntFunction<Page<T>> source, Consumer<String> onError) {
        super(10);
        this.table = table;
        loader = new Service<>() {
            @Override protected Task<Page<T>> createTask() {
                int page = requested;
                return new Task<>() {
                    @Override protected Page<T> call() { return source.apply(page); }
                };
            }
        };
        loader.setExecutor(Async.pool());
        loader.setOnSucceeded(e -> show(loader.getValue()));
        loader.setOnFailed(e -> onError.accept(Async.message(loader.getException())));
        progress.setMaxSize(34, 34);
        progress.visibleProperty().bind(loader.runningProperty());
        StackPane stack = new StackPane(table, progress);
        VBox.setVgrow(stack, Priority.ALWAYS);
        table.setPrefHeight(560);
        getChildren().addAll(stack, Ui.row(8, info, Ui.grow(), back, next));
        back.setDisable(true);
        next.setDisable(true);
    }

    private int number() { return current == null ? 0 : current.number(); }

    public void open(int page) {
        requested = Math.max(0, page);
        loader.restart();
    }

    public void reload() { open(number()); }

    private void show(Page<T> p) {
        current = p;
        if (p.rows().isEmpty() && p.number() > 0) { open(0); return; }
        table.rows(p.rows());
        table.scrollTo(0);
        long first = (long) p.number() * p.size();
        info.setText(p.total() == 0 ? "No entries" : (first + 1) + " to " + (first + p.rows().size()) + " of " + p.total());
        back.setDisable(p.number() == 0);
        next.setDisable(p.number() + 1 >= p.pages());
    }

    public static int size() { return SIZE; }
}
