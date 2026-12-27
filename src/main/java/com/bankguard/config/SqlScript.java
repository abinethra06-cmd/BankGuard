package com.bankguard.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Runs a .sql file. Understands comments, quoted text and the DELIMITER command, like MySQL Workbench. */
public final class SqlScript {
    private SqlScript() { }

    public static String load(String name) {
        try (InputStream in = SqlScript.class.getResourceAsStream("/database/" + name)) {
            if (in == null) throw new IllegalStateException("The file database/" + name + " is missing.");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static int run(Connection c, String sql) throws SQLException {
        List<String> statements = split(sql);
        try (Statement s = c.createStatement()) {
            for (String one : statements) s.execute(one);
        }
        return statements.size();
    }

    static List<String> split(String sql) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String delimiter = ";";
        boolean quoted = false;
        for (String line : sql.split("\\R")) {
            if (!quoted && (line.isBlank() || line.strip().startsWith("--"))) continue;
            if (!quoted && line.strip().toUpperCase().startsWith("DELIMITER ")) { delimiter = line.strip().substring(10).strip(); continue; }
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch == '\\' && quoted && i + 1 < line.length()) { current.append(ch).append(line.charAt(++i)); continue; }
                if (ch == '\'') quoted = !quoted;
                if (!quoted && line.startsWith("-- ", i)) break;
                if (!quoted && line.startsWith(delimiter, i)) {
                    if (!current.toString().isBlank()) out.add(current.toString().strip());
                    current.setLength(0);
                    i += delimiter.length() - 1;
                } else {
                    current.append(ch);
                }
            }
            current.append('\n');
        }
        if (!current.toString().isBlank()) out.add(current.toString().strip());
        return out;
    }
}
