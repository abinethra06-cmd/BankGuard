package com.bankguard.config;

import static org.junit.jupiter.api.Assertions.*;

import com.bankguard.exception.ValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppConfigTest {
    @Test void readsEnvFiles() {
        Map<String, String> v = AppConfig.parseEnv("\uFEFF# comment\nDB_HOST=localhost\n\nDB_PASSWORD = \"a=b#c\" \r\nBROKEN\nX='y'");
        assertEquals(Map.of("DB_HOST", "localhost", "DB_PASSWORD", "a=b#c", "X", "y"), v);
    }

    @Test void explainsMissingSettings() {
        ValidationException e = assertThrows(ValidationException.class, () -> new AppConfig(Map.of()).require("DB_PASSWORD"));
        assertTrue(e.getMessage().contains("DB_PASSWORD"));
    }

    @Test void refusesUnsafeDatabaseNames() { assertThrows(ValidationException.class, () -> new AppConfig(Map.of("DB_NAME", "x?user=root")).jdbcUrl("DB_NAME")); }

    @Test void demoModeIsOffByDefault() {
        assertFalse(new AppConfig(Map.of()).demoMode());
        assertTrue(new AppConfig(Map.of("BANKGUARD_DEMO", "true")).demoMode());
    }

    @Test void splitsSqlScripts() {
        List<String> s = SqlScript.split("-- note\nSELECT 'a;b'; SELECT 2; -- end\nDELIMITER $$\nCREATE PROCEDURE p() BEGIN SELECT 1; END$$\nDELIMITER ;\nCALL p();");
        assertEquals(List.of("SELECT 'a;b'", "SELECT 2", "CREATE PROCEDURE p() BEGIN SELECT 1; END", "CALL p()"), s);
    }

    @Test void explainsDatabaseProblems() {
        assertTrue(Database.explain(new RuntimeException("Access denied for user")).contains("DB_PASSWORD"));
        assertTrue(Database.explain(new RuntimeException("Unknown database 'x'")).contains("setup"));
        assertTrue(Database.explain(new RuntimeException("Communications link failure")).contains("services.msc"));
    }
}
