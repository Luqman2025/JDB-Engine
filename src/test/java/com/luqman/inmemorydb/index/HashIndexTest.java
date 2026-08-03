package com.luqman.inmemorydb.index;

import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.model.Row;
import com.luqman.inmemorydb.storage.Table;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HashIndexTest {

    @Test
    void hashIndexTracksMatchingRows() {
        HashIndex index = new HashIndex();
        Row row = new Row();
        row.put("name", "Alice");
        index.add("Alice", row);

        assertEquals(1, index.get("Alice").size());
        index.remove("Alice", row);
        assertEquals(0, index.get("Alice").size());
    }

    @Test
    void tableCreatesAndUsesHashIndex() {
        Table table = new Table("users", List.of(
                new Column("id", DataType.INT, true, false),
                new Column("name", DataType.STRING, false, false)
        ));
        table.insert(List.of("id", "name"), List.of(1, "Alice"));
        table.createHashIndex("name");

        var result = table.select(List.of(new com.luqman.inmemorydb.query.Commands.WildcardItem()), new com.luqman.inmemorydb.query.Commands.ComparisonCondition("name", com.luqman.inmemorydb.query.Commands.ComparisonOperator.EQ, "Alice"), null, null, false, java.util.concurrent.Executors.newSingleThreadExecutor());
        assertEquals(1, result.rows().size());
    }
}
