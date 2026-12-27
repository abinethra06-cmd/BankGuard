package com.bankguard.controller;

import com.bankguard.config.AppContext;
import com.bankguard.notification.NotificationListener;
import com.bankguard.security.Session;
import com.bankguard.view.Async;
import com.bankguard.view.Icons;
import com.bankguard.view.Ui;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

/** Main window after the login: sidebar, top bar, page area, toasts, notification count and automatic logout. */
public final class ShellController {
    /** One entry of the sidebar. The page is created when it is opened, so it always starts with fresh data. */
    record Route(String key, String name, String icon, Supplier<PageController> page) { }

    private final AppContext app;
    private final Session session;
    private final Navigator navigator;
    private final Map<String, Route> routes = new LinkedHashMap<>();
    private final Map<String, Button> buttons = new HashMap<>();
    private final VBox sidebar = new VBox();
    private final StackPane center = new StackPane();
    private final VBox toasts = new VBox(8);
    private final Label count = new Label();
    private final ProgressIndicator progress = new ProgressIndicator();
    private final Label brand = Ui.text("BankGuard", "brand");
    private final NotificationListener listener = this::onNotification;
    private final Timeline watch = new Timeline(new KeyFrame(Duration.seconds(5), e -> checkSession()));
    private final javafx.event.EventHandler<javafx.scene.input.InputEvent> activity = e -> touched();
    private PageController current;
    private boolean collapsed;
    private int running;
    private long lastTouch;

    ShellController(AppContext app, Session session, Navigator navigator) {
        this.app = app;
        this.session = session;
        this.navigator = navigator;
        Routes.of(this).forEach(r -> routes.put(r.key(), r));
    }

    public AppContext app() { return app; }
    public Session session() { return session; }
    public Window window() { return navigator.window(); }

    Node view() {
        BorderPane frame = new BorderPane(center, topbar(), null, null, sidebar());
        toasts.setPickOnBounds(false);
        toasts.setAlignment(Pos.BOTTOM_RIGHT);
        toasts.setPadding(new Insets(20));
        toasts.setMouseTransparent(true);
        return new StackPane(frame, toasts);
    }

    private Node sidebar() {
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(236);
        Node shield = Icons.of("shield", 26);
        ((StackPane) shield).getChildren().getFirst().setStyle("-fx-fill: #4CC7B9;");
        HBox head = Ui.row(10, shield, brand);
        head.setPadding(new Insets(4, 8, 16, 8));
        VBox list = new VBox(2);
        for (Route r : routes.values()) {
            Button b = Ui.button(r.name(), r.icon(), () -> open(r.key()), "nav");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setMinWidth(0);
            b.setTooltip(new Tooltip(r.name()));
            buttons.put(r.key(), b);
            list.getChildren().add(b);
        }
        ScrollPane scroll = Ui.scroll(list);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        Button out = Ui.button("Log out", "logout", () -> navigator.closeSession("Logout by the user", "You are logged out."), "nav");
        out.setMaxWidth(Double.MAX_VALUE);
        out.setMinWidth(0);
        out.setTooltip(new Tooltip("Log out"));
        buttons.put("logout", out);
        sidebar.getChildren().setAll(head, scroll, out);
        return sidebar;
    }

    private void collapse() {
        collapsed = !collapsed;
        sidebar.setPrefWidth(collapsed ? 66 : 236);
        brand.setVisible(!collapsed);
        brand.setManaged(!collapsed);
        buttons.values().forEach(b -> b.setContentDisplay(collapsed ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT));
    }

    private Node topbar() {
        count.getStyleClass().add("count");
        count.setVisible(false);
        count.setMouseTransparent(true);
        StackPane.setAlignment(count, Pos.TOP_RIGHT);
        Button bell = icon("bell", "Notifications", () -> open("notifications"));
        progress.setMaxSize(20, 20);
        progress.setPrefSize(20, 20);
        progress.setVisible(false);
        VBox who = Ui.column(0, Ui.text(session.name(), "strong"), Ui.text(session.role().label(), "muted", "small"));
        who.getChildren().forEach(n -> ((Label) n).setMinWidth(Region.USE_PREF_SIZE));
        Label sim = Ui.text("Simulation: no real money", "badge", "neutral");
        sim.setMinWidth(Region.USE_PREF_SIZE);
        HBox bar = Ui.row(10, icon("menu", "Make the menu smaller or wider", this::collapse), sim, Ui.grow(), progress, icon("moon", "Change between light and dark", navigator::toggleDark), new StackPane(bell, count), Icons.of("person", 24), who);
        bar.getStyleClass().add("topbar");
        return bar;
    }

    private static Button icon(String icon, String name, Runnable action) {
        Button b = Ui.button("", icon, action, "flat");
        b.setTooltip(new Tooltip(name));
        b.setAccessibleText(name);
        return b;
    }

    // ---- life

    void start() {
        app.center().subscribe(listener);
        navigator.scene().addEventFilter(MouseEvent.ANY, activity);
        navigator.scene().addEventFilter(KeyEvent.ANY, activity);
        watch.setCycleCount(Timeline.INDEFINITE);
        watch.play();
        open(routes.keySet().iterator().next());
        countUnread();
    }

    void stop(String reason) {
        watch.stop();
        app.center().unsubscribe(listener);
        navigator.scene().removeEventFilter(MouseEvent.ANY, activity);
        navigator.scene().removeEventFilter(KeyEvent.ANY, activity);
        Async.pool().submit(() -> app.auth().logout(session, reason));
    }

    private void touched() {
        long now = System.nanoTime();
        if (now - lastTouch < 1_000_000_000L) return;   // once a second is enough
        lastTouch = now;
        app.sessions().touch(session);
    }

    private void checkSession() {
        if (!app.sessions().isActive(session)) navigator.closeSession("Automatic logout after inactivity", "You were logged out because there was no activity.");
    }

    // ---- pages

    public void open(String key) { open(routes.get(key).page().get(), key); }

    /** Opens a page that is not in the menu, for example one investigation. */
    public void open(PageController page, String highlight) {
        current = page;
        buttons.forEach((k, b) -> {
            b.getStyleClass().remove("selected");
            if (k.equals(highlight)) b.getStyleClass().add("selected");
        });
        center.getChildren().setAll(page.view());
        center.requestFocus();
        page.refresh();
    }

    PageController current() { return current; }

    <T> void load(PageController owner, Callable<T> work, Consumer<T> show) {
        busy(1);
        Async.run(work, value -> {
            busy(-1);
            if (owner == current) show.accept(value);   // The user may have opened another page in the meantime.
        }, problem -> {
            busy(-1);
            if (app.sessions().isActive(session)) toast(problem, true);
            else if (navigator.window() != null) checkSession();
        });
    }

    public void busy(int change) {
        running += change;
        progress.setVisible(running > 0);
    }

    public void toast(String message, boolean problem) {
        HBox box = Ui.row(10, Icons.of(problem ? "warning" : "check", 18), Ui.text(message));
        box.getStyleClass().add("toast");
        if (problem) box.getStyleClass().add("bad");
        box.setMaxWidth(420);
        box.setMinHeight(Region.USE_PREF_SIZE);
        toasts.getChildren().add(box);
        PauseTransition wait = new PauseTransition(Duration.seconds(problem ? 7 : 4));
        wait.setOnFinished(e -> toasts.getChildren().remove(box));
        wait.play();
    }

    // ---- notifications

    /** Comes from the notification thread, so it changes to the JavaFX thread first. */
    private void onNotification(long userId) {
        if (userId != session.userId()) return;
        Platform.runLater(() -> {
            if (!app.sessions().isActive(session)) return;
            countUnread();
            if (current instanceof LivePage) current.refresh();
        });
    }

    /** Pages that reload by themselves when something happens, such as dashboards. */
    public interface LivePage { }

    private void countUnread() {
        Async.run(() -> app.support().unread(session), n -> {
            count.setText(n > 99 ? "99+" : String.valueOf(n));
            count.setVisible(n > 0);
        }, problem -> { });
    }
}
