package com.bankguard.model;

/** The three user groups. The ids match the table roles. */
public enum Role {
    CUSTOMER(1, "Customer"), ADMIN(2, "Bank administrator"), ANALYST(3, "Fraud analyst");
    private final int id;
    private final String label;
    Role(int id, String label) { this.id = id; this.label = label; }
    public int id() { return id; }
    public String label() { return label; }
}
