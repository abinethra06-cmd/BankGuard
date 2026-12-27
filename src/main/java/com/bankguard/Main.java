package com.bankguard;

import javafx.application.Application;

/** Start of the program. A class that does not extend Application also starts from a jar file and from jpackage. */
public final class Main {
    private Main() { }

    public static void main(String[] args) { Application.launch(BankGuardApplication.class, args); }
}
