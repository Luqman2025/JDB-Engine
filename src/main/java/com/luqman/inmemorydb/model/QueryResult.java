package com.luqman.inmemorydb.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class QueryResult implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final List<String> headers;
    private final List<LinkedHashMap<String, Object>> rows;
    private final int affectedRows;
    private final String message;

    private QueryResult(List<String> headers, List<LinkedHashMap<String, Object>> rows, int affectedRows, String message) {
        this.headers = headers == null ? List.of() : List.copyOf(headers);
        this.rows = rows == null ? List.of() : List.copyOf(rows);
        this.affectedRows = affectedRows;
        this.message = message;
    }

    public static QueryResult table(List<String> headers, List<LinkedHashMap<String, Object>> rows) {
        return new QueryResult(headers, new ArrayList<>(rows), 0, null);
    }

    public static QueryResult message(String message) {
        return new QueryResult(List.of(), List.of(), 0, message);
    }

    public static QueryResult affected(String message, int affectedRows) {
        return new QueryResult(List.of(), List.of(), affectedRows, message);
    }

    public static QueryResult scalar(String label, Object value) {
        LinkedHashMap<String, Object> row = new LinkedHashMap<>();
        row.put(label, value);
        return new QueryResult(List.of(label), List.of(row), 0, null);
    }

    public List<String> headers() {
        return headers;
    }

    public List<LinkedHashMap<String, Object>> rows() {
        return rows;
    }

    public int affectedRows() {
        return affectedRows;
    }

    public String message() {
        return message;
    }

    public boolean isTable() {
        return !rows.isEmpty() || !headers.isEmpty();
    }

    public String toDisplayString() {
        if (message != null) {
            return message;
        }
        if (rows.isEmpty()) {
            return headers.isEmpty() ? "(0 rows)" : String.join(" | ", headers) + System.lineSeparator() + "(0 rows)";
        }
        List<Integer> widths = new ArrayList<>();
        for (String header : headers) {
            widths.add(header.length());
        }
        for (Map<String, Object> row : rows) {
            int index = 0;
            for (String header : headers) {
                String text = String.valueOf(row.get(header));
                widths.set(index, Math.max(widths.get(index), text.length()));
                index++;
            }
        }
        StringBuilder builder = new StringBuilder();
        builder.append(renderLine(headers, widths)).append(System.lineSeparator());
        for (Map<String, Object> row : rows) {
            List<String> values = new ArrayList<>();
            for (String header : headers) {
                values.add(String.valueOf(row.get(header)));
            }
            builder.append(renderLine(values, widths)).append(System.lineSeparator());
        }
        builder.append(rows.size()).append(rows.size() == 1 ? " row" : " rows");
        return builder.toString();
    }

    private static String renderLine(List<String> values, List<Integer> widths) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                builder.append(" | ");
            }
            builder.append(padRight(values.get(index), widths.get(index)));
        }
        return builder.toString();
    }

    private static String padRight(String value, int width) {
        StringBuilder builder = new StringBuilder(value == null ? "null" : value);
        while (builder.length() < width) {
            builder.append(' ');
        }
        return builder.toString();
    }
}
