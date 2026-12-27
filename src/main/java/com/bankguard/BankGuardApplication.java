package com.bankguard;

import com.bankguard.config.AppConfig;
import com.bankguard.config.AppContext;
import com.bankguard.config.Database;
import com.bankguard.controller.Navigator;
import com.bankguard.controller.StartPages;
import com.bankguard.security.PasswordHasher;
import com.bankguard.view.Async;
import java.time.Clock;
import java.util.List;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/** Life of the window: load fonts, connect to MySQL in the background, show the first page, close everything at the end. */
public final class BankGuardApplication extends Application {
    private AppContext context;
    private Navigator navigator;

    @Override public void start(Stage stage) {
        for (String f : List.of("NotoSans-Regular.ttf", "NotoSans-Bold.ttf")) Font.loadFont(getClass().getResourceAsStream("/fonts/" + f), 13);
        navigator = new Navigator(stage);
        stage.setTitle("BankGuard");
        for (int size : new int[]{32, 64, 256}) stage.getIcons().add(new Image(getClass().getResourceAsStream("/icons/bankguard-" + size + ".png")));
        stage.setMinWidth(960);
        stage.setMinHeight(620);
        stage.setWidth(1320);
        stage.setHeight(840);
        connect();
        stage.show();
    }

    private void connect() {
        navigator.show(StartPages.loading());
        Async.run(() -> {
            AppConfig config = AppConfig.load();
            AppContext created = new AppContext(Database.connect(config), Clock.systemUTC(), new PasswordHasher());
            navigator.setDemo(config.demoMode());
            return created;
        }, created -> {
            context = created;
            navigator.setApp(created);
            navigator.welcome();
        }, problem -> navigator.show(StartPages.databaseProblem(problem, this::connect)));
    }

    /** Called by JavaFX when the last window closes. */
    @Override public void stop() {
        if (navigator != null) navigator.closeShell();
        Async.shutdown();
        if (context != null) context.close();
    }
}
