package com.luqman.inmemorydb.storage;

import com.luqman.inmemorydb.exception.DatabaseException;
import com.luqman.inmemorydb.index.HashIndex;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.model.QueryResult;
import com.luqman.inmemorydb.model.Row;
import com.luqman.inmemorydb.query.Commands;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class Table implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    private static final int PARALLEL_SELECT_THRESHOLD = 5_000;

    private final String name;
    private final List<Column> columns;
    private final List<Row> rows;
    private final Map<String, HashIndex> indexes;
    private long autoIncrementSeed;
    private transient ReentrantReadWriteLock lock;

    public Table(String name, List<Column> columns) {
        this.name = Objects.requireNonNull(name, "name");
        this.columns = new ArrayList<>(Objects.requireNonNull(columns, "columns"));
        this.rows = new ArrayList<>();
        this.indexes = new LinkedHashMap<>();
        this.autoIncrementSeed = 1L;
        initialize();
    }

    public String name() {
        return name;
    }

    public List<Column> columns() {
        return List.copyOf(columns);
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

    public QueryResult describe() {
        return withReadLock(() -> {
            List<String> headers = List.of("column", "type", "primary_key", "auto_increment");
            List<LinkedHashMap<String, Object>> rows = new ArrayList<>();
            for (Column column : columns) {
                LinkedHashMap<String, Object> row = new LinkedHashMap<>();
                row.put("column", column.name());
                row.put("type", column.dataType().name());
                row.put("primary_key", column.primaryKey());
                row.put("auto_increment", column.autoIncrement());
                rows.add(row);
            }
            return QueryResult.table(headers, rows);
        });
    }

    public QueryResult insert(List<String> insertColumns, List<Object> values) {
        return withWriteLock(() -> {
            Map<String, Object> incomingValues = buildIncomingValues(insertColumns, values);
            Row row = new Row();
            for (Column column : columns) {
                Object rawValue = incomingValues.get(normalize(column.name()));
                Object convertedValue;
                if (rawValue == null && column.autoIncrement()) {
                    convertedValue = nextAutoIncrementValue(column);
                } else {
                    if (rawValue == null) {
                        throw new DatabaseException("Column " + column.name() + " cannot be null");
                    }
                    convertedValue = column.dataType().convert(rawValue);
                }
                if (column.autoIncrement() && convertedValue instanceof Number number) {
                    autoIncrementSeed = Math.max(autoIncrementSeed, number.longValue() + 1L);
                }
                if (column.primaryKey() && convertedValue == null) {
                    throw new DatabaseException("Primary key column " + column.name() + " cannot be null");
                }
                HashIndex index = indexes.get(normalize(column.name()));
                if (column.primaryKey() && index != null && index.containsKey(convertedValue)) {
                    throw new DatabaseException("Duplicate primary key value: " + convertedValue);
                }
                row.put(column.name(), convertedValue);
            }
            rows.add(row);
            updateIndexesOnInsert(row);
            return QueryResult.affected("1 row inserted into " + name, 1);
        });
    }

    public QueryResult select(List<Commands.SelectItem> items,
                              Commands.Condition where,
                              Commands.OrderBy orderBy,
                              Integer limit,
                              boolean distinct,
                              ExecutorService executorService) {
        return withReadLock(() -> {
            List<Row> candidateRows = snapshotRows(where);
            List<Row> filteredRows = filterRows(candidateRows, where, executorService);
            if (Commands.hasAggregate(items)) {
                if (!Commands.allAggregates(items)) {
                    throw new DatabaseException("Aggregate queries cannot mix aggregate and non-aggregate columns");
                }
                return aggregateResult(items, filteredRows);
            }
            if (orderBy != null) {
                filteredRows.sort(orderComparator(orderBy));
            }
            List<LinkedHashMap<String, Object>> projectedRows = projectRows(items, filteredRows);
            if (distinct) {
                projectedRows = new ArrayList<>(new LinkedHashSet<>(projectedRows));
            }
            if (limit != null && limit >= 0 && limit < projectedRows.size()) {
                projectedRows = new ArrayList<>(projectedRows.subList(0, limit));
            }
            return QueryResult.table(resolveHeaders(items), projectedRows);
        });
    }

    public QueryResult update(Map<String, Object> assignments, Commands.Condition where) {
        return withWriteLock(() -> {
            int affected = 0;
            for (Row row : rows) {
                if (where != null && !where.matches(row)) {
                    continue;
                }
                updateRow(row, assignments);
                affected++;
            }
            return QueryResult.affected(affected + " row(s) updated in " + name, affected);
        });
    }

    public QueryResult delete(Commands.Condition where) {
        return withWriteLock(() -> {
            int affected = 0;
            var iterator = rows.iterator();
            while (iterator.hasNext()) {
                Row row = iterator.next();
                if (where != null && !where.matches(row)) {
                    continue;
                }
                removeFromIndexes(row);
                iterator.remove();
                affected++;
            }
            return QueryResult.affected(affected + " row(s) deleted from " + name, affected);
        });
    }

    public QueryResult createHashIndex(String columnName) {
        return withWriteLock(() -> {
            String normalized = normalize(columnName);
            Column column = getColumnOrThrow(columnName);
            HashIndex index = new HashIndex();
            index.rebuild(rows, row -> row.get(column.name()));
            indexes.put(normalized, index);
            return QueryResult.message("Hash index created on " + name + "." + column.name());
        });
    }

    public boolean hasIndex(String columnName) {
        return indexes.containsKey(normalize(columnName));
    }

    public void initialize() {
        lock = new ReentrantReadWriteLock();
        if (hasPrimaryKey()) {
            Column primaryKeyColumn = columns.stream().filter(Column::primaryKey).findFirst().orElseThrow();
            indexes.putIfAbsent(normalize(primaryKeyColumn.name()), new HashIndex());
        }
    }

    private Map<String, Object> buildIncomingValues(List<String> insertColumns, List<Object> values) {
        if (insertColumns == null || insertColumns.isEmpty()) {
            Map<String, Object> mappedValues = new LinkedHashMap<>();
            int valueIndex = 0;
            for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
                Column column = columns.get(columnIndex);
                int remainingColumns = columns.size() - columnIndex;
                int remainingValues = values.size() - valueIndex;
                if (column.autoIncrement() && remainingValues < remainingColumns) {
                    mappedValues.put(normalize(column.name()), null);
                    continue;
                }
                if (valueIndex >= values.size()) {
                    throw new DatabaseException("Expected " + columns.size() + " values but received " + values.size());
                }
                mappedValues.put(normalize(column.name()), values.get(valueIndex++));
            }
            if (valueIndex != values.size()) {
                throw new DatabaseException("Expected " + columns.size() + " values but received " + values.size());
            }
            return mappedValues;
        }
        if (insertColumns.size() != values.size()) {
            throw new DatabaseException("Column count and value count do not match");
        }
        Map<String, Object> mappedValues = new LinkedHashMap<>();
        for (int index = 0; index < insertColumns.size(); index++) {
            mappedValues.put(normalize(insertColumns.get(index)), values.get(index));
        }
        return mappedValues;
    }

    private List<Row> snapshotRows(Commands.Condition where) {
        if (where instanceof Commands.ComparisonCondition comparison && comparison.operator() == Commands.ComparisonOperator.EQ) {
            HashIndex index = indexes.get(normalize(comparison.columnName()));
            if (index != null) {
                return new ArrayList<>(index.get(comparison.value()));
            }
        }
        return new ArrayList<>(rows);
    }

    private List<Row> filterRows(List<Row> candidates, Commands.Condition where, ExecutorService executorService) {
        if (where == null) {
            return candidates;
        }
        if (candidates.size() < PARALLEL_SELECT_THRESHOLD || executorService == null) {
            List<Row> filtered = new ArrayList<>();
            for (Row row : candidates) {
                if (where.matches(row)) {
                    filtered.add(row);
                }
            }
            return filtered;
        }
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors());
        int chunkSize = Math.max(1, candidates.size() / threads);
        List<Callable<List<Row>>> tasks = new ArrayList<>();
        for (int start = 0; start < candidates.size(); start += chunkSize) {
            int from = start;
            int to = Math.min(candidates.size(), start + chunkSize);
            List<Row> chunk = candidates.subList(from, to);
            tasks.add(() -> {
                List<Row> filtered = new ArrayList<>();
                for (Row row : chunk) {
                    if (where.matches(row)) {
                        filtered.add(row);
                    }
                }
                return filtered;
            });
        }
        try {
            List<Future<List<Row>>> futures = executorService.invokeAll(tasks);
            List<Row> filtered = new ArrayList<>();
            for (Future<List<Row>> future : futures) {
                filtered.addAll(future.get());
            }
            return filtered;
        } catch (Exception exception) {
            throw wrap(exception);
        }
    }

    private QueryResult aggregateResult(List<Commands.SelectItem> items, List<Row> rows) {
        LinkedHashMap<String, Object> row = new LinkedHashMap<>();
        for (Commands.SelectItem item : items) {
            Commands.AggregateItem aggregateItem = (Commands.AggregateItem) item;
            row.put(aggregateItem.label(), aggregate(aggregateItem, rows));
        }
        return QueryResult.table(new ArrayList<>(row.keySet()), List.of(row));
    }

    private Object aggregate(Commands.AggregateItem item, List<Row> rows) {
        return switch (item.function()) {
            case COUNT -> count(item.columnName(), rows);
            case SUM -> sum(item.columnName(), rows);
            case AVG -> average(item.columnName(), rows);
            case MIN -> minimum(item.columnName(), rows);
            case MAX -> maximum(item.columnName(), rows);
        };
    }

    private long count(String columnName, List<Row> rows) {
        if ("*".equals(columnName)) {
            return rows.size();
        }
        long count = 0;
        for (Row row : rows) {
            if (row.get(columnName) != null) {
                count++;
            }
        }
        return count;
    }

    private Object sum(String columnName, List<Row> rows) {
        double total = 0.0;
        for (Row row : rows) {
            Object value = row.get(columnName);
            if (value instanceof Number number) {
                total += number.doubleValue();
            }
        }
        return total;
    }

    private Object average(String columnName, List<Row> rows) {
        double total = 0.0;
        long count = 0;
        for (Row row : rows) {
            Object value = row.get(columnName);
            if (value instanceof Number number) {
                total += number.doubleValue();
                count++;
            }
        }
        return count == 0 ? null : total / count;
    }

    private Object minimum(String columnName, List<Row> rows) {
        Object minimum = null;
        for (Row row : rows) {
            Object value = row.get(columnName);
            if (value == null) {
                continue;
            }
            if (minimum == null || DataType.compareValues(value, minimum) < 0) {
                minimum = value;
            }
        }
        return minimum;
    }

    private Object maximum(String columnName, List<Row> rows) {
        Object maximum = null;
        for (Row row : rows) {
            Object value = row.get(columnName);
            if (value == null) {
                continue;
            }
            if (maximum == null || DataType.compareValues(value, maximum) > 0) {
                maximum = value;
            }
        }
        return maximum;
    }

    private Comparator<Row> orderComparator(Commands.OrderBy orderBy) {
        return (left, right) -> {
            Object leftValue = left.get(orderBy.columnName());
            Object rightValue = right.get(orderBy.columnName());
            int comparison = DataType.compareValues(leftValue, rightValue);
            return orderBy.ascending() ? comparison : -comparison;
        };
    }

    private List<LinkedHashMap<String, Object>> projectRows(List<Commands.SelectItem> items, List<Row> rows) {
        List<LinkedHashMap<String, Object>> projectedRows = new ArrayList<>();
        if (items.size() == 1 && Commands.isWildcardItem(items.get(0))) {
            for (Row row : rows) {
                LinkedHashMap<String, Object> projected = new LinkedHashMap<>();
                for (Column column : columns) {
                    projected.put(column.name(), row.get(column.name()));
                }
                projectedRows.add(projected);
            }
            return projectedRows;
        }
        for (Row row : rows) {
            LinkedHashMap<String, Object> projected = new LinkedHashMap<>();
            for (Commands.SelectItem item : items) {
                if (item instanceof Commands.ColumnItem columnItem) {
                    projected.put(columnItem.columnName(), row.get(columnItem.columnName()));
                }
            }
            projectedRows.add(projected);
        }
        return projectedRows;
    }

    private List<String> resolveHeaders(List<Commands.SelectItem> items) {
        if (items.size() == 1 && Commands.isWildcardItem(items.get(0))) {
            List<String> headers = new ArrayList<>();
            for (Column column : columns) {
                headers.add(column.name());
            }
            return headers;
        }
        List<String> headers = new ArrayList<>();
        for (Commands.SelectItem item : items) {
            headers.add(item.label());
        }
        return headers;
    }

    private void updateRow(Row row, Map<String, Object> assignments) {
        for (Map.Entry<String, Object> entry : assignments.entrySet()) {
            Column column = getColumnOrThrow(entry.getKey());
            Object oldValue = row.get(column.name());
            Object newValue = column.dataType().convert(entry.getValue());
            if (column.primaryKey()) {
                HashIndex index = indexes.get(normalize(column.name()));
                if (index != null && !Objects.equals(oldValue, newValue) && index.containsKey(newValue)) {
                    throw new DatabaseException("Duplicate primary key value: " + newValue);
                }
            }
            row.put(column.name(), newValue);
            updateIndexForColumn(column.name(), oldValue, newValue, row);
            if (column.autoIncrement() && newValue instanceof Number number) {
                autoIncrementSeed = Math.max(autoIncrementSeed, number.longValue() + 1L);
            }
        }
    }

    private void updateIndexesOnInsert(Row row) {
        for (Column column : columns) {
            HashIndex index = indexes.get(normalize(column.name()));
            if (index != null) {
                index.add(row.get(column.name()), row);
            }
        }
    }

    private void removeFromIndexes(Row row) {
        for (Column column : columns) {
            HashIndex index = indexes.get(normalize(column.name()));
            if (index != null) {
                index.remove(row.get(column.name()), row);
            }
        }
    }

    private void updateIndexForColumn(String columnName, Object oldValue, Object newValue, Row row) {
        HashIndex index = indexes.get(normalize(columnName));
        if (index != null) {
            index.replace(oldValue, newValue, row);
        }
    }

    private Object nextAutoIncrementValue(Column column) {
        if (!(column.dataType() == DataType.INT || column.dataType() == DataType.LONG)) {
            throw new DatabaseException("AUTO_INCREMENT is supported only for INT or LONG columns");
        }
        long value = autoIncrementSeed++;
        if (column.dataType() == DataType.INT) {
            return Integer.valueOf((int) value);
        }
        return Long.valueOf(value);
    }

    private Column getColumnOrThrow(String columnName) {
        for (Column column : columns) {
            if (column.name().equalsIgnoreCase(columnName)) {
                return column;
            }
        }
        throw new DatabaseException("Unknown column: " + columnName);
    }

    private boolean hasPrimaryKey() {
        return columns.stream().anyMatch(Column::primaryKey);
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
        initialize();
    }
}
