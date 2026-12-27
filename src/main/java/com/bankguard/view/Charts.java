package com.bankguard.view;

import com.bankguard.dto.MonthValue;
import com.bankguard.dto.NamedValue;
import com.bankguard.util.Money;
import com.bankguard.util.Text;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.Chart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import javafx.util.StringConverter;

/** Charts with one axis, quiet grid lines and a tooltip for each value. */
public final class Charts {
    private static final java.time.format.DateTimeFormatter MONTH = java.time.format.DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);

    private Charts() { }

    /** 2026-07 becomes Jul. The charts never cover more than six months. */
    public static String month(String yearMonth) { return MONTH.format(YearMonth.parse(yearMonth)); }

    private static NumberAxis numbers(boolean rupees) {
        NumberAxis y = new NumberAxis();
        y.setMinorTickVisible(false);
        y.setForceZeroInRange(true);
        y.setTickLabelFormatter(new StringConverter<>() {
            @Override public String toString(Number n) { return rupees ? Money.compact(BigDecimal.valueOf(n.doubleValue())) : n.doubleValue() == Math.rint(n.doubleValue()) ? String.valueOf(n.longValue()) : ""; }
            @Override public Number fromString(String s) { return 0; }
        });
        return y;
    }

    private static <C extends Chart> C prepare(C chart, String description) {
        chart.setAnimated(false);
        chart.setPrefHeight(250);
        chart.setMinHeight(220);
        chart.setMinWidth(0);
        chart.setAccessibleText(description);
        return chart;
    }

    private static void tip(Node node, String text) {
        Tooltip t = new Tooltip(text);
        t.setShowDelay(Duration.millis(80));
        Tooltip.install(node, t);
    }

    private static String value(BigDecimal v, boolean rupees) { return rupees ? Money.format(v) : v.stripTrailingZeros().toPlainString(); }

    public static Node bars(List<NamedValue> data, boolean rupees, String description) {
        if (data.isEmpty()) return nothing();
        BarChart<String, Number> chart = prepare(new BarChart<>(new CategoryAxis(), numbers(rupees)), description);
        chart.setLegendVisible(false);
        chart.setCategoryGap(data.size() > 7 ? 8 : 14);
        XYChart.Series<String, Number> s = new XYChart.Series<>();
        for (NamedValue v : data) s.getData().add(new XYChart.Data<>(v.name(), v.value()));
        chart.getData().add(s);
        for (int i = 0; i < data.size(); i++) tip(s.getData().get(i).getNode(), data.get(i).name() + ": " + value(data.get(i).value(), rupees));
        return chart;
    }

    /** Two groups for each month. The missing months between are shown as zero. */
    public static Node pairs(List<MonthValue> data, String first, String second, boolean rupees, String description) {
        if (data.isEmpty()) return nothing();
        BarChart<String, Number> chart = prepare(new BarChart<>(new CategoryAxis(), numbers(rupees)), description);
        chart.setBarGap(2);
        chart.setCategoryGap(12);
        series(chart, data, first, second, rupees);
        return chart;
    }

    public static Node lines(List<MonthValue> data, String first, String second, boolean rupees, String description) {
        if (data.isEmpty()) return nothing();
        LineChart<String, Number> chart = prepare(new LineChart<>(new CategoryAxis(), numbers(rupees)), description);
        series(chart, data, first, second, rupees);
        return chart;
    }

    private static void series(XYChart<String, Number> chart, List<MonthValue> data, String first, String second, boolean rupees) {
        XYChart.Series<String, Number> a = new XYChart.Series<>();
        XYChart.Series<String, Number> b = new XYChart.Series<>();
        a.setName(first);
        b.setName(second);
        List<MonthValue> all = fill(data);
        for (MonthValue v : all) {
            a.getData().add(new XYChart.Data<>(MONTH.format(v.month()), v.first()));
            b.getData().add(new XYChart.Data<>(MONTH.format(v.month()), v.second()));
        }
        chart.getData().add(a);
        chart.getData().add(b);
        for (int i = 0; i < all.size(); i++) {
            tip(a.getData().get(i).getNode(), MONTH.format(all.get(i).month()) + ", " + first + ": " + value(all.get(i).first(), rupees));
            tip(b.getData().get(i).getNode(), MONTH.format(all.get(i).month()) + ", " + second + ": " + value(all.get(i).second(), rupees));
        }
    }

    private static List<MonthValue> fill(List<MonthValue> data) {
        Map<YearMonth, MonthValue> known = data.stream().collect(Collectors.toMap(MonthValue::month, v -> v));
        List<MonthValue> out = new ArrayList<>();
        for (YearMonth m = data.getFirst().month(); !m.isAfter(data.getLast().month()); m = m.plusMonths(1)) out.add(known.getOrDefault(m, new MonthValue(m, BigDecimal.ZERO, BigDecimal.ZERO)));
        return out;
    }

    /** Horizontal bars with the value at the end: good for long names. Drawn with simple boxes, so nothing is cut off. */
    public static Node ranking(List<NamedValue> data, boolean rupees) {
        if (data.isEmpty()) return nothing();
        double max = data.stream().mapToDouble(v -> v.value().doubleValue()).max().orElse(1);
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(9);
        ColumnConstraints names = new ColumnConstraints();
        names.setPercentWidth(44);
        ColumnConstraints bars = new ColumnConstraints();
        bars.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(names, bars);
        int row = 0;
        for (NamedValue v : data) {
            Region bar = new Region();
            bar.setStyle("-fx-background-color: -c1; -fx-background-radius: 0 4 4 0;");
            bar.setMinHeight(14);
            bar.setMaxHeight(14);
            HBox track = new HBox(bar);
            track.setAlignment(Pos.CENTER_LEFT);
            bar.prefWidthProperty().bind(track.widthProperty().multiply(max == 0 ? 0 : v.value().doubleValue() / max));
            bar.setMinWidth(2);
            Label number = Ui.text(value(v.value(), rupees), "strong", "small");
            number.setMinWidth(Region.USE_PREF_SIZE);
            g.addRow(row++, Ui.text(v.name(), "small"), track, number);
            tip(track, v.name() + ": " + value(v.value(), rupees));
        }
        return g;
    }

    /** @param risk true uses the four fixed risk colors */
    public static Node pie(List<NamedValue> data, boolean rupees, boolean risk, String description) {
        if (data.isEmpty()) return nothing();
        BigDecimal total = data.stream().map(NamedValue::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        PieChart chart = prepare(new PieChart(), description);
        chart.setLegendVisible(false);
        chart.setLabelsVisible(false);
        chart.setStartAngle(90);
        if (risk) chart.getStyleClass().add("risk-pie");
        GridPane names = new GridPane();
        names.setHgap(10);
        names.setVgap(8);
        names.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < data.size(); i++) {
            NamedValue v = data.get(i);
            long percent = Math.round(v.value().doubleValue() * 100 / Math.max(total.doubleValue(), 1));
            chart.getData().add(new PieChart.Data(Text.label(v.name()), v.value().doubleValue()));
            Region dot = new Region();
            dot.setMinSize(10, 10);
            dot.setMaxSize(10, 10);
            dot.setStyle("-fx-background-radius: 5; -fx-background-color: " + (risk ? "-" + v.name().toLowerCase() : "-c" + (i % 5 + 1)) + ";");
            Label share = Ui.text(value(v.value(), rupees) + " (" + (percent == 0 ? "<1" : percent) + "%)", "muted", "small");
            share.setMinWidth(Region.USE_PREF_SIZE);
            names.addRow(i, dot, Ui.text(Text.label(v.name()), "small"), share);
        }
        for (int i = 0; i < data.size(); i++) tip(chart.getData().get(i).getNode(), Text.label(data.get(i).name()) + ": " + value(data.get(i).value(), rupees));
        // Small slices are hard to see, so each number is also written next to the chart.
        chart.setPrefWidth(210);
        HBox both = Ui.row(12, Ui.wide(chart), names);
        names.setMinWidth(Region.USE_PREF_SIZE);
        return both;
    }

    private static Node nothing() { return Ui.empty("chart", "No data yet", "The chart appears after the first transactions."); }
}
