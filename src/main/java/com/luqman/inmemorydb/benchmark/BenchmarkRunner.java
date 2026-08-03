package com.luqman.inmemorydb.benchmark;

import com.luqman.inmemorydb.engine.DatabaseEngine;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class BenchmarkRunner {

    private BenchmarkRunner() {
    }

    public static void main(String[] args) {
        List<Integer> datasetSizes = List.of(1_000, 10_000, 50_000, 100_000);
        System.out.println("Java In-Memory Database Benchmark");
        for (int size : datasetSizes) {
            runBenchmark(size);
        }
    }

    private static void runBenchmark(int rows) {
        try (DatabaseEngine engine = new DatabaseEngine()) {
            engine.createTable("benchmark_users", List.of(
                    new Column("id", DataType.INT, true, true),
                    new Column("name", DataType.STRING, false, false),
                    new Column("score", DataType.DOUBLE, false, false)
            ));
            long memoryBeforeInsert = usedMemory();
            long insertTime = time(() -> {
                for (int index = 0; index < rows; index++) {
                    engine.insert("benchmark_users", List.of("name", "score"), List.of("user-" + index, (double) index));
                }
            });
            long memoryAfterInsert = usedMemory();
            long selectTime = time(() -> engine.select("benchmark_users", List.of(new Commands.WildcardItem()), null, null, null, false));
            long updateTime = time(() -> engine.update("benchmark_users", Map.of("score", 42.0), null));
            long deleteTime = time(() -> engine.delete("benchmark_users", null));
            long memoryAfterDelete = usedMemory();

            System.out.println("Rows: " + rows);
            System.out.println("  INSERT: " + millis(insertTime) + " ms, memory delta: " + formatMb(memoryAfterInsert - memoryBeforeInsert));
            System.out.println("  SELECT: " + millis(selectTime) + " ms");
            System.out.println("  UPDATE: " + millis(updateTime) + " ms");
            System.out.println("  DELETE: " + millis(deleteTime) + " ms, memory delta after delete: " + formatMb(memoryAfterDelete - memoryBeforeInsert));
        }
    }

    private static long time(Runnable runnable) {
        long start = System.nanoTime();
        runnable.run();
        return System.nanoTime() - start;
    }

    private static long usedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static long millis(long nanos) {
        return nanos / 1_000_000L;
    }

    private static String formatMb(long bytes) {
        return String.format("%.2f MB", bytes / 1024.0 / 1024.0);
    }
}
