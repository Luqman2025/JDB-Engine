package com.luqman.inmemorydb.cli;

import com.luqman.inmemorydb.engine.DatabaseEngine;
import com.luqman.inmemorydb.model.QueryResult;

import java.util.Scanner;

public final class InteractiveShell {

    private final DatabaseEngine engine;

    public InteractiveShell(DatabaseEngine engine) {
        this.engine = engine;
    }

    public void start() {
        System.out.println("Java In-Memory Database Engine");
        System.out.println("Type EXIT to quit.");
        try (Scanner scanner = new Scanner(System.in)) {
            StringBuilder buffer = new StringBuilder();
            while (true) {
                System.out.print("db> ");
                if (!scanner.hasNextLine()) {
                    break;
                }
                String line = scanner.nextLine();
                if (line.equalsIgnoreCase("exit") || line.equalsIgnoreCase("quit")) {
                    break;
                }
                buffer.append(line).append(' ');
                if (!line.contains(";")) {
                    continue;
                }
                String[] statements = buffer.toString().split(";");
                for (String statement : statements) {
                    String sql = statement.trim();
                    if (sql.isEmpty()) {
                        continue;
                    }
                    try {
                        QueryResult result = engine.execute(sql);
                        System.out.println(result.toDisplayString());
                    } catch (RuntimeException exception) {
                        System.out.println("Error: " + exception.getMessage());
                    }
                }
                buffer.setLength(0);
            }
        }
    }
}
