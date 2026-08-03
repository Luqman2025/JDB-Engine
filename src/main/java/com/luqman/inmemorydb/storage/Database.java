package com.luqman.inmemorydb.storage;

import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.query.Commands;

import java.io.Serial;
import java.io.Serializable;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class Database implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Map<String, Table> tables;
    private transient ReentrantReadWriteLock lock;

    public Database() {
        this.tables = new LinkedHashMap<>();
        initialize();
    }

    public <T> T withReadLock(Callable<T> action) {
        lock.readLock().lock();
        try {
            return action.call();
        } catch (Exception exception) {
            throw wrap(exception);
        } finally {
            lock.readLock().unlock();
        }
    }

    public <T> T withWriteLock(Callable<T> action) {
        lock.writeLock().lock();
        try {
            return action.call();
        } catch (Exception exception) {
            throw wrap(exception);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void createTable(String tableName, List<Column> columns) {
        withWriteLock(() -> {
            String normalized = normalize(tableName);
            if (tables.containsKey(normalized)) {
                throw new DatabaseException("Table already exists: " + tableName);
            }
            tables.put(normalized, new Table(tableName, columns));
            return null;
        });
    }

    public void dropTable(String tableName) {
        withWriteLock(() -> {
            Table removed = tables.remove(normalize(tableName));
            if (removed == null) {
                throw new DatabaseException("Table not found: " + tableName);
            }
            return null;
        });
    }

    public Table getTable(String tableName) {
        return withReadLock(() -> {
            Table table = tables.get(normalize(tableName));
            if (table == null) {
                throw new DatabaseException("Table not found: " + tableName);
            }
            return table;
        });
    }

    public List<String> tableNames() {
        return withReadLock(() -> new ArrayList<>(tables.values().stream().map(Table::name).toList()));
    }

    public QueryResultHolder describe() {
        return withReadLock(() -> new QueryResultHolder(tableNames()));
    }

    public void restoreTransientState() {
        initialize();
        for (Table table : tables.values()) {
            table.initialize();
        }
    }

    private void initialize() {
        lock = new ReentrantReadWriteLock();
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private DatabaseException wrap(Exception exception) {
        if (exception instanceof DatabaseException databaseException) {
            return databaseException;
        }
        return new DatabaseException(exception.getMessage(), exception);
    }

    private void readObject(ObjectInputStream inputStream) throws IOException, ClassNotFoundException {
        inputStream.defaultReadObject();
        restoreTransientState();
    }

    public record QueryResultHolder(List<String> tableNames) {
    }
}
