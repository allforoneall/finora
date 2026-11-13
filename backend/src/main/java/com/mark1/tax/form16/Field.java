package com.mark1.tax.form16;

public record Field<T>(T value, double confidence) {

    public static <T> Field<T> high(T value) {
        return new Field<>(value, value == null ? 0.0 : 0.95);
    }

    public static <T> Field<T> medium(T value) {
        return new Field<>(value, value == null ? 0.0 : 0.75);
    }

    public static <T> Field<T> low(T value) {
        return new Field<>(value, value == null ? 0.0 : 0.4);
    }

    public Field<T> verified() {
        return value == null ? this : new Field<>(value, 0.99);
    }

    public Field<T> suspect() {
        return value == null ? this : new Field<>(value, Math.min(confidence, 0.5));
    }
}
