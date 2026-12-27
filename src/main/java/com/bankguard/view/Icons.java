package com.bankguard.view;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/** Vector icons from icons.properties. They need no internet and follow the text color. */
public final class Icons {
    private static final Properties PATHS = new Properties();

    static {
        try (InputStream in = Icons.class.getResourceAsStream("/icons/icons.properties")) {
            PATHS.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Icons() { }

    public static Node of(String name, double size) {
        String path = PATHS.getProperty(name);
        if (path == null) throw new IllegalArgumentException("Unknown icon: " + name);
        SVGPath shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("icon");
        shape.setScaleX(size / 24);
        shape.setScaleY(size / 24);
        StackPane box = new StackPane(shape);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }

    public static Node of(String name) { return of(name, 18); }
}
