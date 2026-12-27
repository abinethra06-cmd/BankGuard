package com.bankguard.config;

import com.bankguard.exception.ValidationException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Settings from environment variables or from a local .env file. Java does not read .env files by itself,
 * so {@link #parseEnv} does it. Real environment variables win over the file.
 */
public final class AppConfig {
    /** All times are stored in UTC and shown in this zone. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private final Map<String, String> values;

    public AppConfig(Map<String, String> values) { this.values = Map.copyOf(values); }

    public static AppConfig load() {
        Map<String, String> all = new HashMap<>();
        // BANKGUARD_HOME lets the packaged application find its .env next to the program.
        for (String folder : new String[]{System.getenv("BANKGUARD_HOME"), System.getProperty("user.home") + "/.bankguard", "."}) {
            if (folder == null) continue;
            Path file = Path.of(folder, ".env");
            if (Files.isRegularFile(file)) {
                try {
                    all.putAll(parseEnv(Files.readString(file)));
                } catch (IOException e) {
                    throw new ValidationException("The file " + file.toAbsolutePath() + " could not be read.");
                }
            }
        }
        all.putAll(System.getenv());
        return new AppConfig(all);
    }

    /** Reads KEY=value lines. Ignores empty lines and comments, and removes quotes around a value. */
    public static Map<String, String> parseEnv(String text) {
        Map<String, String> out = new HashMap<>();
        for (String line : text.replace("\uFEFF", "").lines().map(String::strip).toList()) {
            int eq = line.indexOf('=');
            if (line.startsWith("#") || eq < 1) continue;
            String value = line.substring(eq + 1).strip();
            if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"") || value.startsWith("'") && value.endsWith("'")))
                value = value.substring(1, value.length() - 1);
            out.put(line.substring(0, eq).strip(), value);
        }
        return out;
    }

    public Optional<String> get(String key) { return Optional.ofNullable(values.get(key)).filter(v -> !v.isBlank()); }

    public String require(String key) {
        return get(key).orElseThrow(() -> new ValidationException("The setting " + key + " is missing. Copy .env.example to .env and fill it in, or run scripts/setup.ps1."));
    }

    public String jdbcUrl(String database) {
        String name = get(database).orElseGet(() -> require(database));
        if (!name.matches("[A-Za-z0-9_]{1,60}")) throw new ValidationException("The database name may contain only letters, numbers and _.");
        // allowPublicKeyRetrieval is needed for local servers without TLS. Use sslMode=REQUIRED for a remote server.
        return "jdbc:mysql://" + get("DB_HOST").orElse("localhost") + ":" + get("DB_PORT").orElse("3306") + "/" + name
                + "?" + get("DB_OPTIONS").orElse("allowPublicKeyRetrieval=true&useSSL=false&characterEncoding=UTF-8");
    }

    public boolean demoMode() { return get("BANKGUARD_DEMO").map(Boolean::parseBoolean).orElse(false); }
}
