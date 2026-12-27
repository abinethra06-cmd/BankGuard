package com.bankguard.config;

/**
 * Logins of the fictional demo data. They exist only after seed.sql was loaded, and the login page shows them only with BANKGUARD_DEMO=true.
 * Never load the demo data into a database with real users.
 */
public enum DemoMode {
    CUSTOMER("Customer", "customer@bankguard.demo"), ADMIN("Administrator", "admin@bankguard.demo"), ANALYST("Fraud analyst", "analyst@bankguard.demo");

    public static final String PASSWORD = "Demo@1234";
    public static final String PIN = "2580";
    private final String label;
    private final String email;

    DemoMode(String label, String email) { this.label = label; this.email = email; }

    public String label() { return label; }
    public String email() { return email; }
}
