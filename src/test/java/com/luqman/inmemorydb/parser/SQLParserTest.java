package com.luqman.inmemorydb.parser;

import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.query.Commands;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SQLParserTest {

    private final SQLParser parser = new SQLParser();

    @Test
    void parsesCreateTableStatement() {
        Commands.SqlCommand command = parser.parse("CREATE TABLE users(id INT PRIMARY KEY AUTO_INCREMENT, name STRING);");

        Commands.CreateTable createTable = assertInstanceOf(Commands.CreateTable.class, command);
        assertEquals("users", createTable.tableName());
        List<Column> columns = createTable.columns();
        assertEquals(2, columns.size());
        assertEquals("id", columns.get(0).name());
        assertEquals(DataType.INT, columns.get(0).dataType());
        assertTrue(columns.get(0).primaryKey());
        assertTrue(columns.get(0).autoIncrement());
    }

    @Test
    void parsesSelectWithWhereOrderAndLimit() {
        Commands.SqlCommand command = parser.parse("SELECT DISTINCT name FROM users WHERE id >= 10 ORDER BY name DESC LIMIT 5;");

        Commands.Select select = assertInstanceOf(Commands.Select.class, command);
        assertTrue(select.distinct());
        assertEquals("users", select.tableName());
        assertEquals(1, select.items().size());
        assertEquals("name", select.items().get(0).label());
        assertEquals(5, select.limit());
        assertEquals("name", select.orderBy().columnName());
        assertTrue(!select.orderBy().ascending());
    }
}
