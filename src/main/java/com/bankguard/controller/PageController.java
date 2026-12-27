package com.bankguard.controller;

import com.bankguard.config.AppContext;
import com.bankguard.report.ReportData;
import com.bankguard.report.ReportWriter;
import com.bankguard.security.Session;
import com.bankguard.view.Ui;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Base of all pages after the login. A page builds its view once and loads its data in the background. */
public abstract class PageController {
    protected final AppContext app;
    protected final Session session;
    protected final ShellController shell;

    protected PageController(ShellController shell) {
        this.shell = shell;
        this.app = shell.app();
        this.session = shell.session();
    }

    public abstract Node view();

    /** Called when the page opens and when new messages arrive. Pages with a form keep the input. */
    public void refresh() { }

    /** Page title with buttons on the right side. */
    protected static HBox title(String name, String hint, Node... actions) {
        VBox left = Ui.column(2, Ui.text(name, "page-title"));
        if (hint != null) left.getChildren().add(Ui.text(hint, "muted"));
        HBox h = Ui.row(10, Ui.wide(left));
        h.getChildren().addAll(actions);
        return h;
    }

    protected static Node page(Node... content) {
        VBox v = new VBox(content);
        v.getStyleClass().add("page");
        ScrollPane s = Ui.scroll(v);
        s.setFitToHeight(true);
        return s;
    }

    protected <T> void load(Callable<T> work, Consumer<T> show) { shell.load(this, work, show); }

    /** Runs a change, then shows a message and reloads the page. */
    protected void change(Runnable work, String success) { change(work, success, this::refresh); }

    protected void change(Runnable work, String success, Runnable after) {
        load(() -> { work.run(); return true; }, x -> {
            shell.toast(success, false);
            after.run();
        });
    }

    /** Lets the user choose a file and writes the report in the background. */
    protected void export(Callable<ReportData> source, String name, boolean csv) {
        FileChooser f = new FileChooser();
        f.setTitle("Save report");
        f.setInitialFileName(name.replace(' ', '_') + (csv ? ".csv" : ".pdf"));
        f.getExtensionFilters().add(csv ? new FileChooser.ExtensionFilter("CSV file", "*.csv") : new FileChooser.ExtensionFilter("PDF file", "*.pdf"));
        java.io.File chosen = f.showSaveDialog(shell.window());
        if (chosen == null) return;
        String ending = csv ? ".csv" : ".pdf";
        Path target = chosen.getName().toLowerCase().endsWith(ending) ? chosen.toPath() : chosen.toPath().resolveSibling(chosen.getName() + ending);
        load(() -> { ReportWriter.forFile(target).save(source.call(), target); return target; }, t -> shell.toast("Saved: " + t.getFileName(), false));
    }
}
