package com.luqman.inmemorydb.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Row implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final LinkedHashMap<String, Object> values = new LinkedHashMap<>();

    public Row() {
    }

    public Row(Map<String, Object> initialValues) {
        values.putAll(initialValues);
    }

    public Object get(String columnName) {
        return values.get(columnName);
    }

    public void put(String columnName, Object value) {
        values.put(columnName, value);
    }

    public Map<String, Object> values() {
        return Collections.unmodifiableMap(values);
    }

    public Row copy() {
        return new Row(values);
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
