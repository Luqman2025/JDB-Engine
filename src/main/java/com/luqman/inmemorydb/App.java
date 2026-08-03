package com.luqman.inmemorydb;

import com.luqman.inmemorydb.cli.InteractiveShell;
import com.luqman.inmemorydb.engine.DatabaseEngine;

public final class App {

    private App() {
    }

    public static void main(String[] args) {
        try (DatabaseEngine engine = new DatabaseEngine()) {
            new InteractiveShell(engine).start();
        }
    }
}
