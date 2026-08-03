package com.luqman.inmemorydb.index;

import com.luqman.inmemorydb.model.Row;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class HashIndex implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Map<Object, LinkedHashSet<Row>> buckets = new LinkedHashMap<>();

    public void add(Object key, Row row) {
        buckets.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(row);
    }

    public void remove(Object key, Row row) {
        Set<Row> bucket = buckets.get(key);
        if (bucket == null) {
            return;
        }
        bucket.remove(row);
        if (bucket.isEmpty()) {
            buckets.remove(key);
        }
    }

    public void replace(Object oldKey, Object newKey, Row row) {
        if (Objects.equals(oldKey, newKey)) {
            return;
        }
        remove(oldKey, row);
        add(newKey, row);
    }

    public boolean containsKey(Object key) {
        return buckets.containsKey(key);
    }

    public List<Row> get(Object key) {
        Set<Row> bucket = buckets.get(key);
        if (bucket == null) {
            return List.of();
        }
        return new ArrayList<>(bucket);
    }

    public void rebuild(Iterable<Row> rows, java.util.function.Function<Row, Object> keyExtractor) {
        buckets.clear();
        for (Row row : rows) {
            add(keyExtractor.apply(row), row);
        }
    }
}
