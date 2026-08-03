package com.luqman.inmemorydb.engine;

import com.luqman.inmemorydb.concurrency.QueryExecutor;
import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.QueryResult;
import com.luqman.inmemorydb.parser.SQLParser;
import com.luqman.inmemorydb.persistence.SnapshotManager;
import com.luqman.inmemorydb.query.Commands;
import com.luqman.inmemorydb.storage.Database;
import com.luqman.inmemorydb.storage.Table;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

public final class DatabaseEngine implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseEngine.class);
    private static final Path DEFAULT_SNAPSHOT = Path.of("database.snapshot");

    private final SQLParser parser;
    private final QueryExecutor queryExecutor;
    private final ExecutorService selectExecutor;
    private Database database;

    public DatabaseEngine() {
        this.parser = new SQLParser();
        int threads = Math.max(2, Runtime.getRuntime().availableProcessors());
        this.queryExecutor = new QueryExecutor(threads);
        this.selectExecutor = java.util.concurrent.Executors.newFixedThreadPool(threads);
        this.database = new Database();
    }

    public QueryResult execute(String sql) {
        long start = System.nanoTime();
        LOGGER.info("Executing query: {}", sql);
        try {
            Commands.SqlCommand command = parser.parse(sql);
            QueryResult result = command.execute(this);
            logExecutionTime(sql, start);
            return result;
        } catch (RuntimeException exception) {
            LOGGER.error("Query failed: {}", sql, exception);
            throw exception;
        }
    }

    public Future<QueryResult> executeAsync(String sql) {
        return queryExecutor.submit(() -> execute(sql));
    }

    public QueryResult createTable(String tableName, List<Column> columns) {
        database.createTable(tableName, columns);
        LOGGER.info("Created table {}", tableName);
        return QueryResult.message("Table created: " + tableName);
    }

    public QueryResult dropTable(String tableName) {
        database.dropTable(tableName);
        LOGGER.info("Dropped table {}", tableName);
        return QueryResult.message("Table dropped: " + tableName);
    }

    public QueryResult showTables() {
        List<String> tableNames = database.tableNames();
        var rows = tableNames.stream().map(name -> {
            java.util.LinkedHashMap<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("table_name", name);
            return row;
        }).toList();
        return QueryResult.table(List.of("table_name"), new java.util.ArrayList<>(rows));
    }

    public QueryResult describeTable(String tableName) {
        return database.getTable(tableName).describe();
    }

    public QueryResult insert(String tableName, List<String> columns, List<Object> values) {
        QueryResult result = database.getTable(tableName).insert(columns, values);
        LOGGER.info("Inserted row into {}", tableName);
        return result;
    }

    public QueryResult select(String tableName,
                              List<Commands.SelectItem> items,
                              Commands.Condition where,
                              Commands.OrderBy orderBy,
                              Integer limit,
                              boolean distinct) {
        return database.getTable(tableName).select(items, where, orderBy, limit, distinct, selectExecutor);
    }

    public QueryResult update(String tableName, Map<String, Object> assignments, Commands.Condition where) {
        QueryResult result = database.getTable(tableName).update(assignments, where);
        LOGGER.info("Updated rows in {}", tableName);
        return result;
    }

    public QueryResult delete(String tableName, Commands.Condition where) {
        QueryResult result = database.getTable(tableName).delete(where);
        LOGGER.info("Deleted rows from {}", tableName);
        return result;
    }

    public QueryResult createHashIndex(String tableName, String columnName) {
        QueryResult result = database.getTable(tableName).createHashIndex(columnName);
        LOGGER.info("Created hash index on {}.{}", tableName, columnName);
        return result;
    }

    public QueryResult saveDatabase(Path path) {
        Path target = path == null ? DEFAULT_SNAPSHOT : path;
        SnapshotManager.save(database, target);
        LOGGER.info("Saved database to {}", target);
        return QueryResult.message("Database saved to " + target);
    }

    public QueryResult loadDatabase(Path path) {
        Path source = path == null ? DEFAULT_SNAPSHOT : path;
        database = SnapshotManager.load(source);
        LOGGER.info("Loaded database from {}", source);
        return QueryResult.message("Database loaded from " + source);
    }

    public Table getTable(String tableName) {
        return database.getTable(tableName);
    }

    public Database getDatabase() {
        return database;
    }

    @Override
    public void close() {
        queryExecutor.close();
        selectExecutor.shutdown();
    }

    private void logExecutionTime(String sql, long startNanos) {
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;
        LOGGER.info("Query completed in {} ms: {}", elapsedMillis, sql);
    }
}
