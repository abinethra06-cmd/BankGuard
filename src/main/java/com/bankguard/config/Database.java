package com.bankguard.config;

import com.bankguard.exception.DatabaseOperationException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connection pool and transaction handling in one place.
 * Services pass a lambda. This class commits when it succeeds and rolls back when anything fails.
 */
public final class Database implements AutoCloseable {
    /** Work that needs one connection. It may throw SQLException, unlike java.util.function.Function. */
    @FunctionalInterface
    public interface SqlWork<T> { T run(Connection connection) throws SQLException; }

    private static final Logger log = LoggerFactory.getLogger(Database.class);
    private static final int MAX_TRIES = 3;
    private final HikariDataSource pool;

    public Database(String url, String user, String password) {
        HikariConfig c = new HikariConfig();
        c.setPoolName("bankguard");
        c.setJdbcUrl(url);
        c.setUsername(user);
        c.setPassword(password);
        c.setMaximumPoolSize(10);
        c.setMinimumIdle(1);
        c.setConnectionTimeout(8_000);
        c.setAutoCommit(true);
        // After waiting for a row lock we must see the newest committed data, for example today's transfers.
        c.setTransactionIsolation("TRANSACTION_READ_COMMITTED");
        try {
            pool = new HikariDataSource(c);
        } catch (RuntimeException e) {
            throw new DatabaseOperationException(explain(e), e);
        }
    }

    public static Database connect(AppConfig config) {
        return new Database(config.jdbcUrl("DB_NAME"), config.require("DB_USER"), config.require("DB_PASSWORD"));
    }

    /** Turns technical start-up errors into something a beginner can act on. */
    public static String explain(Throwable e) {
        StringBuilder all = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) all.append(t.getMessage()).append(' ');
        String m = all.toString();
        if (m.contains("Access denied")) return "MySQL refused the user name or password. Check DB_USER and DB_PASSWORD in the .env file.";
        if (m.contains("Unknown database")) return "The database does not exist yet. Run scripts/setup.ps1 first.";
        return "BankGuard cannot reach MySQL. Start the service (Windows: press Win+R, type services.msc, start MySQL84), then check DB_HOST and DB_PORT in the .env file.";
    }

    /** For reading only. Each statement commits by itself. */
    public <T> T read(SqlWork<T> work) {
        try (Connection c = pool.getConnection()) {
            return work.run(c);
        } catch (SQLException e) {
            throw failure(e);
        }
    }

    /** All or nothing. Deadlocks are normal under load, so the whole unit is tried again. */
    public <T> T inTransaction(SqlWork<T> work) {
        for (int attempt = 1; ; attempt++) {
            try (Connection c = pool.getConnection()) {
                c.setAutoCommit(false);
                try {
                    T result = work.run(c);
                    c.commit();
                    return result;
                } catch (SQLException | RuntimeException | Error e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            } catch (SQLException e) {
                if (attempt < MAX_TRIES && isDeadlock(e)) {
                    log.info("Deadlock, trying again ({} of {})", attempt, MAX_TRIES);
                    continue;
                }
                throw failure(e);
            }
        }
    }

    private static boolean isDeadlock(SQLException e) { return e.getErrorCode() == 1213 || "40001".equals(e.getSQLState()); }

    /** The database refuses a duplicate value of a unique key with error 1062. */
    public static boolean isDuplicate(SQLException e) { return e.getErrorCode() == 1062; }

    private static DatabaseOperationException failure(SQLException e) {
        log.error("Database error {} (state {})", e.getErrorCode(), e.getSQLState(), e);
        return new DatabaseOperationException("The database could not complete this action. Nothing was changed. Try again in a moment.", e);
    }

    public boolean healthy() {
        try (Connection c = pool.getConnection()) {
            return c.isValid(3);
        } catch (SQLException e) {
            return false;
        }
    }

    @Override public void close() { pool.close(); }
}
