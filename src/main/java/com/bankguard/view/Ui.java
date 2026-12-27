package com.bankguard.view;

import com.bankguard.util.Text;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Small building blocks, so that all screens look the same. */
public final class Ui {
    private static final Map<String, String> TONES = new HashMap<>();

    static {
        for (String s : "APPROVED ACTIVE LOW RESOLVED SUCCESS FALSE_POSITIVE".split(" ")) TONES.put(s, "good");
        for (String s : "VERIFICATION_REQUIRED PENDING MEDIUM ASSIGNED IN_PROGRESS".split(" ")) TONES.put(s, "warn");
        for (String s : "PENDING_REVIEW HIGH OPEN FROZEN".split(" ")) TONES.put(s, "serious");
        for (String s : "BLOCKED REJECTED FAILED CRITICAL CONFIRMED_FRAUD FAILURE LOCKED".split(" ")) TONES.put(s, "bad");
        for (String s : "UNDER_INVESTIGATION".split(" ")) TONES.put(s, "info");
    }

    private Ui() { }

    public static Label text(String s, String... styles) {
        Label l = new Label(s);
        l.setWrapText(true);
        l.getStyleClass().addAll(styles);
        return l;
    }

    public static Button button(String text, String icon, Runnable action, String... styles) {
        Button b = new Button(text, icon == null ? null : Icons.of(icon, 16));
        b.getStyleClass().addAll(styles);
        b.setOnAction(e -> action.run());
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    /** A status always shows its name. The color only supports it. */
    public static Label badge(Object status) {
        if (status == null) return text("–", "muted");
        Label l = new Label(Text.label(status));
        l.getStyleClass().addAll("badge", TONES.getOrDefault(status.toString(), "neutral"));
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    public static VBox column(double gap, Node... nodes) { return new VBox(gap, nodes); }

    public static HBox row(double gap, Node... nodes) {
        HBox h = new HBox(gap, nodes);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    public static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    public static <N extends Node> N wide(N node) {
        HBox.setHgrow(node, Priority.ALWAYS);
        if (node instanceof Region r) r.setMaxWidth(Double.MAX_VALUE);
        return node;
    }

    public static VBox card(String title, Node... content) {
        VBox v = new VBox(12);
        v.getStyleClass().add("card");
        if (title != null) v.getChildren().add(text(title, "card-title"));
        v.getChildren().addAll(content);
        return v;
    }

    /** One number with its name. */
    public static VBox tile(String name, String value, String hint) {
        Label number = text(value, "big");
        number.setMinHeight(Region.USE_PREF_SIZE);
        VBox v = new VBox(3, text(name, "muted", "small"), number);
        if (hint != null) v.getChildren().add(text(hint, "muted", "small"));
        v.getStyleClass().addAll("card", "tile");
        return v;
    }

    /** Places boxes in equal columns. The number of columns follows the width of the window. */
    public static Pane grid(double minWidth, Node... nodes) {
        GridPane g = new GridPane();
        g.setHgap(14);
        g.setVgap(14);
        int[] current = {0};
        Consumer<Double> arrange = width -> {
            int columns = Math.max(1, Math.min(nodes.length, (int) ((width + 14) / (minWidth + 14))));
            if (columns == current[0]) return;
            current[0] = columns;
            g.getChildren().clear();
            g.getColumnConstraints().clear();
            for (int i = 0; i < columns; i++) {
                ColumnConstraints c = new ColumnConstraints();
                c.setPercentWidth(100.0 / columns);
                c.setHgrow(Priority.ALWAYS);
                g.getColumnConstraints().add(c);
            }
            for (int i = 0; i < nodes.length; i++) {
                if (nodes[i] instanceof Region r) { r.setMaxWidth(Double.MAX_VALUE); r.setMaxHeight(Double.MAX_VALUE); }
                g.add(nodes[i], i % columns, i / columns);
            }
        };
        arrange.accept(1000.0);
        g.widthProperty().addListener((o, a, w) -> { if (w.doubleValue() > 0) Platform.runLater(() -> arrange.accept(w.doubleValue())); });
        g.setMinWidth(0);
        return g;
    }

    /** Input with a visible label above it. */
    public static VBox field(String name, Control input) {
        Label l = new Label(name);
        l.getStyleClass().add("field-label");
        l.setLabelFor(input);
        input.setMaxWidth(Double.MAX_VALUE);
        return new VBox(5, l, input);
    }

    public static TextField input(String prompt) {
        TextField f = new TextField();
        f.setPromptText(prompt);
        return f;
    }

    public static PasswordField secret(String prompt) {
        PasswordField f = new PasswordField();
        f.setPromptText(prompt);
        return f;
    }

    public static TextArea area(String prompt, int rows) {
        TextArea a = new TextArea();
        a.setPromptText(prompt);
        a.setWrapText(true);
        a.setPrefRowCount(rows);
        // Tab moves to the next field instead of writing a tab character.
        a.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown()) {
                e.consume();
                a.fireEvent(new KeyEvent(a, a, KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, e.isShiftDown(), true, false, false));
            }
        });
        return a;
    }

    public static <T> ComboBox<T> choice(List<T> values, java.util.function.Function<T, String> name, T selected) {
        ComboBox<T> c = new ComboBox<>(FXCollections.observableArrayList(values));
        c.setConverter(new StringConverter<>() {
            @Override public String toString(T v) { return v == null ? "" : name.apply(v); }
            @Override public T fromString(String s) { return null; }
        });
        c.setValue(selected);
        return c;
    }

    /** Choice of an enum value. The first entry means: no filter. */
    public static <E extends Enum<E>> ComboBox<Optional<E>> filter(String all, E[] values) {
        List<Optional<E>> list = new ArrayList<>();
        list.add(Optional.empty());
        for (E v : values) list.add(Optional.of(v));
        return choice(list, o -> o.map(Text::label).orElse(all), Optional.empty());
    }

    public static DatePicker date(String prompt, LocalDate value) {
        DatePicker d = new DatePicker(value);
        d.setPromptText(prompt);
        d.setPrefWidth(140);
        d.setConverter(new StringConverter<>() {
            private final java.time.format.DateTimeFormatter format = java.time.format.DateTimeFormatter.ofPattern("dd-MM-uuuu");
            @Override public String toString(LocalDate v) { return v == null ? "" : format.format(v); }
            @Override public LocalDate fromString(String s) {
                try { return s == null || s.isBlank() ? null : LocalDate.parse(s.strip().replace('/', '-').replace('.', '-'), format); } catch (java.time.format.DateTimeParseException e) { return null; }
            }
        });
        return d;
    }

    /** @param tone info, good, warn or bad */
    public static HBox notice(String tone, String message) {
        Label l = wide(text(message));
        HBox h = row(10, Icons.of(tone.equals("good") ? "check" : tone.equals("info") ? "info" : "warning", 18), l);
        h.getStyleClass().addAll("notice", tone);
        h.setMinHeight(Region.USE_PREF_SIZE);
        return h;
    }

    public static VBox empty(String icon, String title, String hint) {
        Node i = Icons.of(icon, 40);
        VBox v = new VBox(8, i, text(title, "strong"), text(hint, "muted"));
        v.setAlignment(Pos.CENTER);
        v.setPadding(new Insets(28));
        return v;
    }

    /** Label and value pairs in two columns. */
    public static GridPane facts(String... pairs) {
        GridPane g = new GridPane();
        g.setHgap(18);
        g.setVgap(8);
        ColumnConstraints names = new ColumnConstraints();
        names.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(names, values);
        for (int i = 0; i < pairs.length; i += 2) {
            Label name = text(pairs[i], "muted");
            name.setMinWidth(Region.USE_PREF_SIZE);
            g.addRow(i / 2, name, text(Text.orDash(pairs[i + 1]), "strong"));
        }
        return g;
    }

    public static ScrollPane scroll(Node content) {
        ScrollPane s = new ScrollPane(content);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        s.getStyleClass().add("scroll");
        return s;
    }

    /** Only digits, with a maximum length: for PIN, code and account number. */
    public static <F extends TextField> F digits(F field, int max) {
        field.setTextFormatter(new TextFormatter<>(c -> c.getControlNewText().matches("\\d{0," + max + "}") ? c : null));
        return field;
    }

    public static char[] chars(TextField f) { return f.getText() == null ? new char[0] : f.getText().toCharArray(); }
}
