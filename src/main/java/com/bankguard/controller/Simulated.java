package com.bankguard.controller;

import java.util.List;

/** Invented devices and places. The customer picks them. The application never reads a real device or GPS position. */
public final class Simulated {
    public static final List<String> DEVICES = List.of("Personal laptop", "Office desktop", "Android phone", "iPhone", "New phone", "Unknown device");
    public static final List<String> LOCATIONS = List.of("Chennai", "Coimbatore", "Bengaluru", "Hyderabad", "Kochi", "Mumbai", "Pune", "Delhi", "Kolkata", "Dubai", "Singapore");

    private Simulated() { }
}
