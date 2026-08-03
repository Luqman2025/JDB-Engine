package com.luqman.inmemorydb.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

public final class Column implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String name;
    private final DataType dataType;
    private final boolean primaryKey;
    private final boolean autoIncrement;

    public Column(String name, DataType dataType, boolean primaryKey, boolean autoIncrement) {
        this.name = Objects.requireNonNull(name, "name").trim();
        this.dataType = Objects.requireNonNull(dataType, "dataType");
        this.primaryKey = primaryKey;
        this.autoIncrement = autoIncrement;
    }

    public String name() {
        return name;
    }

    public DataType dataType() {
        return dataType;
    }

    public boolean primaryKey() {
        return primaryKey;
    }

    public boolean autoIncrement() {
        return autoIncrement;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Column column)) {
            return false;
        }
        return primaryKey == column.primaryKey
                && autoIncrement == column.autoIncrement
                && name.equalsIgnoreCase(column.name)
                && dataType == column.dataType;
    }

    @Override
    public int hashCode() {
        return Objects.hash(name.toLowerCase(), dataType, primaryKey, autoIncrement);
    }
}
