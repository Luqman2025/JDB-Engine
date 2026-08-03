package com.luqman.inmemorydb.model;

import com.luqman.inmemorydb.exception.DatabaseException;

public enum DataType {
    INT {
        @Override
        public Object convert(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Integer integer) {
                return integer;
            }
            if (value instanceof Number number) {
                return number.intValue();
            }
            if (value instanceof String text) {
                return Integer.parseInt(text.trim());
            }
            throw unsupported(value);
        }
    },
    LONG {
        @Override
        public Object convert(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Long longValue) {
                return longValue;
            }
            if (value instanceof Number number) {
                return number.longValue();
            }
            if (value instanceof String text) {
                return Long.parseLong(text.trim());
            }
            throw unsupported(value);
        }
    },
    DOUBLE {
        @Override
        public Object convert(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Double doubleValue) {
                return doubleValue;
            }
            if (value instanceof Number number) {
                return number.doubleValue();
            }
            if (value instanceof String text) {
                return Double.parseDouble(text.trim());
            }
            throw unsupported(value);
        }
    },
    STRING {
        @Override
        public Object convert(Object value) {
            if (value == null) {
                return null;
            }
            return String.valueOf(value);
        }
    },
    BOOLEAN {
        @Override
        public Object convert(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof Boolean booleanValue) {
                return booleanValue;
            }
            if (value instanceof String text) {
                return Boolean.parseBoolean(text.trim());
            }
            throw unsupported(value);
        }
    };

    public abstract Object convert(Object value);

    public static DataType from(String text) {
        try {
            return DataType.valueOf(text.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new DatabaseException("Unsupported data type: " + text, exception);
        }
    }

    public static int compareValues(Object left, Object right) {
        if (left == right) {
            return 0;
        }
        if (left == null) {
            return -1;
        }
        if (right == null) {
            return 1;
        }
        if (left instanceof Number leftNumber && right instanceof Number rightNumber) {
            return Double.compare(leftNumber.doubleValue(), rightNumber.doubleValue());
        }
        if (left instanceof Boolean leftBoolean && right instanceof Boolean rightBoolean) {
            return Boolean.compare(leftBoolean, rightBoolean);
        }
        if (left instanceof Comparable<?> comparable && left.getClass().isAssignableFrom(right.getClass())) {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Comparable<Object> typedComparable = (Comparable) comparable;
            return typedComparable.compareTo(right);
        }
        return String.valueOf(left).compareTo(String.valueOf(right));
    }

    private static DatabaseException unsupported(Object value) {
        return new DatabaseException("Cannot convert value of type " + value.getClass().getSimpleName());
    }
}
