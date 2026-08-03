package com.luqman.inmemorydb.storage;

import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TableConcurrencyTest {

    @Test
    void concurrentWritesAreSerializedSafely() throws Exception {
        Table table = new Table("users", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("name", DataType.STRING, false, false)
        ));
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int index = 0; index < 100; index++) {
                int id = index;
                tasks.add(() -> {
                    table.insert(List.of("id", "name"), List.of(id, "user-" + id));
                    return null;
                });
            }
            List<Future<Void>> futures = executor.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get();
            }
            assertEquals(100, table.select(List.of(new Commands.WildcardItem()), null, null, null, false, executor).rows().size());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void readWriteLockAllowsParallelReads() throws Exception {
        Table table = new Table("users", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("name", DataType.STRING, false, false)
        ));
        for (int index = 0; index < 100; index++) {
            table.insert(List.of("id", "name"), List.of(index, "user-" + index));
        }
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Integer>> tasks = List.of(
                    () -> table.select(List.of(new Commands.WildcardItem()), null, null, null, false, executor).rows().size(),
                    () -> table.select(List.of(new Commands.WildcardItem()), null, null, null, false, executor).rows().size(),
                    () -> table.select(List.of(new Commands.WildcardItem()), null, null, null, false, executor).rows().size(),
                    () -> table.select(List.of(new Commands.WildcardItem()), null, null, null, false, executor).rows().size()
            );
            List<Future<Integer>> futures = executor.invokeAll(tasks);
            for (Future<Integer> future : futures) {
                assertEquals(100, future.get());
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
