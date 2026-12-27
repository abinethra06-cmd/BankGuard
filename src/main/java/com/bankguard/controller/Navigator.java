package com.bankguard.controller;

import com.bankguard.config.AppContext;
import com.bankguard.security.Session;
import java.io.IOException;
import java.io.UncheckedIOException;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Changes between the start pages and the main window, and holds the scene with its style. */
public final class Navigator {
    private final Scene scene;
    private final StackPane root = new StackPane();
    private AppContext app;
    private volatile boolean demo;
    private ShellController shell;

    public Navigator(Stage stage) {
        scene = new Scene(root, 1320, 840);
        scene.getStylesheets().add(Navigator.class.getResource("/css/app.css").toExternalForm());
        stage.setScene(scene);
    }

    public void setApp(AppContext app) { this.app = app; }
    public void setDemo(boolean demo) { this.demo = demo; }
    public boolean demo() { return demo; }
    public Window window() { return scene.getWindow(); }

    public void show(Node page) { root.getChildren().setAll(page); }

    public void welcome() { show(StartPages.welcome(this::login, this::register)); }

    public void login() { login(null); }

    /** The login page is built with FXML. The controller factory hands over the services (constructor injection). */
    public void login(String message) {
        FXMLLoader loader = new FXMLLoader(Navigator.class.getResource("/fxml/login.fxml"));
        loader.setControllerFactory(type -> new LoginController(app, this, message));
        try {
            show(loader.load());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void register() { show(new RegisterController(app, this).view()); }

    void openShell(Session session) {
        shell = new ShellController(app, session, this);
        show(shell.view());
        shell.start();
    }

    void closeSession(String reason, String message) {
        closeShell(reason);
        login(message);
    }

    public void closeShell() { closeShell("Window closed"); }

    private void closeShell(String reason) {
        if (shell == null) return;
        ShellController old = shell;
        shell = null;
        old.stop(reason);
    }

    void toggleDark() {
        if (!root.getStyleClass().remove("dark")) root.getStyleClass().add("dark");
    }

    Scene scene() { return scene; }
}
