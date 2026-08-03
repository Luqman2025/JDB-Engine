package com.luqman.inmemorydb.persistence;

import com.luqman.inmemorydb.engine.DatabaseEngine;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SnapshotManagerTest {

    @Test
    void savesAndLoadsDatabaseSnapshot() throws Exception {
        Path snapshot = Files.createTempFile("snapshot-manager", ".db");
        try (DatabaseEngine engine = new DatabaseEngine()) {
            engine.createTable("users", List.of(
                    new Column("id", DataType.INT, true, true),
                    new Column("name", DataType.STRING, false, false)
            ));
            engine.insert("users", List.of("name"), List.of("Alice"));
            engine.saveDatabase(snapshot);
        }

        try (DatabaseEngine engine = new DatabaseEngine()) {
            engine.loadDatabase(snapshot);
            var result = engine.select("users", List.of(new Commands.WildcardItem()), null, null, null, false);
            assertEquals(1, result.rows().size());
            assertEquals("Alice", result.rows().get(0).get("name"));
        }
        Files.deleteIfExists(snapshot);
    }
}
