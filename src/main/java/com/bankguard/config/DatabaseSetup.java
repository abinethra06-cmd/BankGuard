package com.bankguard.config;

import com.bankguard.exception.BankGuardException;
import com.bankguard.exception.ValidationException;
import java.io.Console;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

/**
 * Creates the database, the user, the tables and the demo data. Can be run again at any time: existing tables and data stay.
 * It needs a MySQL administrator. The running application uses only the restricted user.
 * Arguments: --demo (load demo data), --test (create the test database), --reset-demo (delete and load the demo data again).
 */
public final class DatabaseSetup {
    private static final String CONFIRMATION = "DELETE DEMO DATA";
    private final AppConfig config;
    private final String database;
    private final String user;

    private DatabaseSetup(AppConfig config, boolean test) {
        this.config = config;
        this.database = test ? config.get("DB_TEST_NAME").orElse("bankguard_test") : config.require("DB_NAME");
        this.user = config.require("DB_USER");
        if (test && (!database.contains("test") || database.equals(config.get("DB_NAME").orElse("")))) throw new ValidationException("The name of the test database must contain \"test\" and must differ from DB_NAME.");
        if (!database.matches("[A-Za-z0-9_]{1,60}") || !user.matches("[A-Za-z0-9_]{1,32}")) throw new ValidationException("DB_NAME and DB_USER may contain only letters, numbers and _.");
        if (user.equalsIgnoreCase("root")) throw new ValidationException("DB_USER must not be root. Use a separate user such as bankguard_user.");
    }

    public static void main(String[] args) {
        List<String> a = List.of(args);
        try {
            DatabaseSetup setup = new DatabaseSetup(AppConfig.load(), a.contains("--test"));
            setup.run(a.contains("--demo"), a.contains("--test"), a.contains("--reset-demo"));
        } catch (BankGuardException e) {
            fail(e.getMessage());
        } catch (SQLException e) {
            String m = String.valueOf(e.getMessage());
            fail(m.contains("Access denied") ? "MySQL refused the administrator login. Check the root password." : m.contains("ommunications link") || m.contains("onnection refused") ? Database.explain(e) : "Database error: " + m);
        }
    }

    private static void fail(String message) {
        System.err.println("ERROR: " + message);
        System.exit(1);
    }

    private void run(boolean demo, boolean test, boolean reset) throws SQLException {
        String admin = config.get("DB_ADMIN_USER").orElse("root");
        String url = "jdbc:mysql://" + config.get("DB_HOST").orElse("localhost") + ":" + config.get("DB_PORT").orElse("3306") + "/?" + config.get("DB_OPTIONS").orElse("allowPublicKeyRetrieval=true&useSSL=false&characterEncoding=UTF-8");
        try (Connection c = DriverManager.getConnection(url, admin, password(admin))) {
            if (reset) reset(c);
            create(c, test);
            if (demo || reset) seed(c);
        }
        System.out.println("Done. The database " + database + " is ready.");
    }

    private String password(String admin) {
        Optional<String> fromEnvironment = config.get("DB_ADMIN_PASSWORD");
        if (fromEnvironment.isPresent()) return fromEnvironment.get();
        Console console = System.console();
        if (console == null) throw new ValidationException("Start this program in a normal terminal, or set DB_ADMIN_PASSWORD for this window.");
        return new String(console.readPassword("MySQL password of %s: ", admin));
    }

    private String host() {
        String h = config.get("DB_HOST").orElse("localhost");
        return h.equals("localhost") || h.equals("127.0.0.1") ? "localhost" : "%";
    }

    /** The scripts use the default names. Other names from the .env file replace them here. */
    private String script(String name) {
        return SqlScript.load(name).replace("'bankguard_user'@'localhost'", "'" + user + "'@'" + host() + "'").replace("bankguard_db", database);
    }

    private void create(Connection c, boolean test) throws SQLException {
        System.out.println("Creating database " + database + " and user " + user + " ...");
        String password = config.require("DB_PASSWORD");
        SqlScript.run(c, "CREATE DATABASE IF NOT EXISTS " + database + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        for (String sql : new String[]{"CREATE USER IF NOT EXISTS ?@? IDENTIFIED BY ?", "ALTER USER ?@? IDENTIFIED BY ?"}) {
            try (PreparedStatement p = c.prepareStatement(sql)) {
                p.setString(1, user);
                p.setString(2, host());
                p.setString(3, password);
                p.execute();
            }
        }
        System.out.println("Creating tables ...");
        SqlScript.run(c, script("schema.sql"));
        SqlScript.run(c, "USE " + database);
        SqlScript.run(c, script("migrations/V2__verification_challenges.sql"));
        SqlScript.run(c, script("indexes.sql"));
        // The tests delete their own data, so they need all rights, but only in the test database.
        SqlScript.run(c, test ? "GRANT ALL PRIVILEGES ON " + database + ".* TO '" + user + "'@'" + host() + "'" : script("grants.sql"));
    }

    private void seed(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + database + ".users")) {
            r.next();
            if (r.getLong(1) > 0) {
                System.out.println("The database already contains users, so no demo data was added.");
                return;
            }
        }
        System.out.println("Loading demo data ...");
        c.setAutoCommit(false);
        try {
            SqlScript.run(c, script("seed.sql"));
            c.commit();
        } catch (SQLException e) {
            c.rollback();
            // CREATE TABLE cannot be rolled back. Without this line the next try would stop at the marker table.
            if (e.getErrorCode() != 1050) SqlScript.run(c, "DROP TABLE IF EXISTS demo_database");
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }

    private void reset(Connection c) throws SQLException {
        String answer = config.get("CONFIRM_RESET").orElse("");
        Console console = System.console();
        if (answer.isEmpty() && console != null) answer = console.readLine("All data in %s will be deleted. Type %s to continue: ", database, CONFIRMATION);
        if (!CONFIRMATION.equals(answer)) throw new ValidationException("Nothing was deleted, because the confirmation text was not entered.");
        System.out.println("Deleting demo data ...");
        SqlScript.run(c, script("reset_demo.sql").replace("SET @confirm = 'NO'", "SET @confirm = '" + CONFIRMATION + "'"));
    }
}
