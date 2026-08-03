package com.luqman.inmemorydb.storage;

import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParallelSelectTest {

    @Test
    void parallelSelectReturnsCorrectRows() {
        Table table = new Table("events", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("category", DataType.STRING, false, false)
        ));
        for (int index = 0; index < 10_000; index++) {
            table.insert(List.of("id", "category"), List.of(index, index % 2 == 0 ? "even" : "odd"));
        }
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            var result = table.select(List.of(new Commands.WildcardItem()), new Commands.ComparisonCondition("category", Commands.ComparisonOperator.EQ, "even"), null, null, false, executor);
            assertEquals(5_000, result.rows().size());
        } finally {
            executor.shutdownNow();
        }
    }
}
