package com.luqman.inmemorydb.query;

import com.luqman.inmemorydb.engine.DatabaseEngine;
import com.luqman.inmemorydb.model.Column;
import com.luqman.inmemorydb.model.DataType;
import com.luqman.inmemorydb.model.QueryResult;
import com.luqman.inmemorydb.model.Row;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class Commands {

    private Commands() {
    }

    public interface SqlCommand {
        QueryResult execute(DatabaseEngine engine);
    }

    public interface SelectItem {
        String label();
    }

    public record WildcardItem() implements SelectItem {
        @Override
        public String label() {
            return "*";
        }
    }

    public record ColumnItem(String columnName) implements SelectItem {
        @Override
        public String label() {
            return columnName;
        }
    }

    public enum AggregateFunction {
        COUNT,
        SUM,
        AVG,
        MIN,
        MAX
    }

    public record AggregateItem(AggregateFunction function, String columnName) implements SelectItem {
        @Override
        public String label() {
            return function.name() + "(" + columnName + ")";
        }
    }

    public record OrderBy(String columnName, boolean ascending) {
    }

    public interface Condition {
        boolean matches(Row row);
    }

    public enum ComparisonOperator {
        EQ,
        NE,
        GT,
        GTE,
        LT,
        LTE
    }

    public record ComparisonCondition(String columnName, ComparisonOperator operator, Object value) implements Condition {

        @Override
        public boolean matches(Row row) {
            Object left = row.get(columnName);
            int comparison = DataType.compareValues(left, value);
            return switch (operator) {
                case EQ -> comparison == 0;
                case NE -> comparison != 0;
                case GT -> comparison > 0;
                case GTE -> comparison >= 0;
                case LT -> comparison < 0;
                case LTE -> comparison <= 0;
            };
        }

        public boolean isEqualityOn(String candidateColumn) {
            return operator == ComparisonOperator.EQ && columnName.equalsIgnoreCase(candidateColumn);
        }
    }

    public enum LogicalOperator {
        AND,
        OR
    }

    public record LogicalCondition(Condition left, LogicalOperator operator, Condition right) implements Condition {
        @Override
        public boolean matches(Row row) {
            return switch (operator) {
                case AND -> left.matches(row) && right.matches(row);
                case OR -> left.matches(row) || right.matches(row);
            };
        }
    }

    public record CreateTable(String tableName, List<Column> columns) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.createTable(tableName, columns);
        }
    }

    public record DropTable(String tableName) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.dropTable(tableName);
        }
    }

    public record ShowTables() implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.showTables();
        }
    }

    public record DescribeTable(String tableName) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.describeTable(tableName);
        }
    }

    public record Insert(String tableName, List<String> columns, List<Object> values) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.insert(tableName, columns, values);
        }
    }

    public record Select(String tableName,
                         List<SelectItem> items,
                         Condition where,
                         OrderBy orderBy,
                         Integer limit,
                         boolean distinct) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.select(tableName, items, where, orderBy, limit, distinct);
        }
    }

    public record Update(String tableName, Map<String, Object> assignments, Condition where) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.update(tableName, assignments, where);
        }
    }

    public record Delete(String tableName, Condition where) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.delete(tableName, where);
        }
    }

    public record SaveDatabase(Path path) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.saveDatabase(path);
        }
    }

    public record LoadDatabase(Path path) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.loadDatabase(path);
        }
    }

    public record CreateIndex(String tableName, String columnName) implements SqlCommand {
        @Override
        public QueryResult execute(DatabaseEngine engine) {
            return engine.createHashIndex(tableName, columnName);
        }
    }

    public static boolean isAggregateItem(SelectItem item) {
        return item instanceof AggregateItem;
    }

    public static boolean isWildcardItem(SelectItem item) {
        return item instanceof WildcardItem;
    }

    public static Path defaultSavePath() {
        return Path.of("database.snapshot");
    }

    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static boolean hasAggregate(List<SelectItem> items) {
        return items.stream().anyMatch(Commands::isAggregateItem);
    }

    public static boolean allAggregates(List<SelectItem> items) {
        return items.stream().allMatch(Commands::isAggregateItem);
    }

    public static String normalize(String value) {
        return Objects.requireNonNull(value, "value").trim().toLowerCase();
    }
}
