package com.bankguard.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Small helper around PreparedStatement. Every value is sent as a parameter,
 * so user input can never become part of the SQL text (SQL injection).
 */
public final class Sql {
    @FunctionalInterface
    public interface Mapper<T> { T map(ResultSet row) throws SQLException; }

    private Sql() { }

    private static void bind(PreparedStatement p, Object... values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            Object v = values[i];
            if (v instanceof Instant t) v = LocalDateTime.ofInstant(t, ZoneOffset.UTC);
            else if (v instanceof Enum<?> e) v = e.name();
            p.setObject(i + 1, v);
        }
    }

    public static <T> List<T> list(Connection c, Mapper<T> mapper, String sql, Object... values) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, values);
            try (ResultSet r = p.executeQuery()) {
                List<T> out = new ArrayList<>();
                while (r.next()) out.add(mapper.map(r));
                return out;
            }
        }
    }

    public static <T> Optional<T> one(Connection c, Mapper<T> mapper, String sql, Object... values) throws SQLException {
        List<T> rows = list(c, mapper, sql, values);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    public static long number(Connection c, String sql, Object... values) throws SQLException {
        return one(c, r -> r.getLong(1), sql, values).orElse(0L);
    }

    public static int update(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql)) {
            bind(p, values);
            return p.executeUpdate();
        }
    }

    /** Runs an INSERT and returns the generated id. */
    public static long insert(Connection c, String sql, Object... values) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(p, values);
            p.executeUpdate();
            try (ResultSet keys = p.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public static Instant instant(ResultSet r, String column) throws SQLException {
        LocalDateTime t = r.getObject(column, LocalDateTime.class);
        return t == null ? null : t.toInstant(ZoneOffset.UTC);
    }

    public static Long longOrNull(ResultSet r, String column) throws SQLException {
        long v = r.getLong(column);
        return r.wasNull() ? null : v;
    }

    public static Integer intOrNull(ResultSet r, String column) throws SQLException {
        int v = r.getInt(column);
        return r.wasNull() ? null : v;
    }
}
