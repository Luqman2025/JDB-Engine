package com.luqman.inmemorydb.engine;

import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.model.QueryResult;
import com.luqman.inmemorydb.query.Commands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseEngineTest {

    private final DatabaseEngine engine = new DatabaseEngine();

    @AfterEach
    void tearDown() {
        engine.close();
    }

    @Test
    void supportsCrudAndAggregates() {
        engine.createTable("users", List.of(
                new Column("id", DataType.INT, true, true),
                new Column("name", DataType.STRING, false, false),
                new Column("score", DataType.DOUBLE, false, false)
        ));
        engine.insert("users", List.of("name", "score"), List.of("Alice", 10.0));
        engine.insert("users", List.of("name", "score"), List.of("Bob", 20.0));

        QueryResult select = engine.select("users", List.of(new Commands.WildcardItem()), null, null, null, false);
        assertEquals(2, select.rows().size());

        QueryResult aggregate = engine.select("users", List.of(new Commands.AggregateItem(Commands.AggregateFunction.COUNT, "*")), null, null, null, false);
        assertEquals(2L, aggregate.rows().get(0).get("COUNT(*)"));

        engine.update("users", Map.of("name", "Bobby"), new Commands.ComparisonCondition("id", Commands.ComparisonOperator.EQ, 2));
        QueryResult updated = engine.select("users", List.of(new Commands.ColumnItem("name")), new Commands.ComparisonCondition("id", Commands.ComparisonOperator.EQ, 2), null, null, false);
        assertEquals("Bobby", updated.rows().get(0).get("name"));

        engine.delete("users", new Commands.ComparisonCondition("id", Commands.ComparisonOperator.EQ, 1));
        QueryResult afterDelete = engine.select("users", List.of(new Commands.WildcardItem()), null, null, null, false);
        assertEquals(1, afterDelete.rows().size());
    }

    @Test
    void saveAndLoadDatabaseRoundTripsData() throws Exception {
        Path snapshot = Files.createTempFile("db-engine", ".snapshot");
        engine.createTable("users", List.of(
                new Column("id", DataType.INT, true, true),
                new Column("name", DataType.STRING, false, false)
        ));
        engine.insert("users", List.of("name"), List.of("Alice"));
        engine.saveDatabase(snapshot);
        engine.dropTable("users");
        engine.loadDatabase(snapshot);

        QueryResult select = engine.select("users", List.of(new Commands.WildcardItem()), null, null, null, false);
        assertEquals(1, select.rows().size());
        assertEquals("Alice", select.rows().get(0).get("name"));
        Files.deleteIfExists(snapshot);
    }

    @Test
    void createHashIndexSupportsLookup() {
        engine.createTable("users", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("name", DataType.STRING, false, false)
        ));
        engine.insert("users", List.of("id", "name"), List.of(1, "Alice"));
        engine.insert("users", List.of("id", "name"), List.of(2, "Bob"));
        engine.createHashIndex("users", "name");

        QueryResult result = engine.select("users", List.of(new Commands.WildcardItem()), new Commands.ComparisonCondition("name", Commands.ComparisonOperator.EQ, "Bob"), null, null, false);
        assertEquals(1, result.rows().size());
        assertEquals(2, result.rows().get(0).get("id"));
    }

    @Test
    void executeAsyncRunsQuery() throws Exception {
        engine.createTable("users", List.of(
                new Column("id", DataType.INT, true, true),
                new Column("name", DataType.STRING, false, false)
        ));
        Future<QueryResult> future = engine.executeAsync("INSERT INTO users VALUES ('Alice');");
        QueryResult result = future.get(5, TimeUnit.SECONDS);
        assertFalse(result.message().isEmpty());
    }

    @Test
    void invalidDuplicatePrimaryKeyFails() {
        engine.createTable("users", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("name", DataType.STRING, false, false)
        ));
        engine.insert("users", List.of("id", "name"), List.of(1, "Alice"));
        assertThrows(DatabaseException.class, () -> engine.insert("users", List.of("id", "name"), List.of(1, "Bob")));
    }
}
