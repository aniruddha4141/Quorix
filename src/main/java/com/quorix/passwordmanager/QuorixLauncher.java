package com.quorix.passwordmanager;

/**
 * Non-Application launcher wrapper supporting shaded uber-JAR and jpackage execution.
 */
public final class QuorixLauncher {

    private QuorixLauncher() {
    }

    public static void main(String[] args) {
        QuorixApplication.main(args);
    }
}
