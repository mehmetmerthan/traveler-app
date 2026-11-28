package com.gezgin.common.settings;

import java.util.Objects;
import java.util.function.Function;

/**
 * A typed runtime setting with its built-in default (BR-2). Instances are declared once, in
 * {@link Settings}; code reads values through {@code RuntimeSettings.get(key)} and never
 * hard-codes a BR-2 number.
 *
 * @param <T> the value type
 */
public final class SettingKey<T> {

    private final String name;
    private final T defaultValue;
    private final Function<String, T> parser;
    private final Function<T, String> formatter;

    private SettingKey(String name, T defaultValue, Function<String, T> parser, Function<T, String> formatter) {
        this.name = Objects.requireNonNull(name, "name");
        this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue");
        this.parser = parser;
        this.formatter = formatter;
    }

    /** A whole-number setting; negative values are rejected on write. */
    static SettingKey<Integer> integer(String name, int defaultValue) {
        return new SettingKey<>(name, defaultValue, Integer::valueOf, String::valueOf);
    }

    /** The key as stored in {@code app_config.key} and listed in BR-2. */
    public String name() {
        return name;
    }

    /** The BR-2 default, used when no override row exists. */
    public T defaultValue() {
        return defaultValue;
    }

    /** Parses a stored value; throws {@link IllegalArgumentException} when it is malformed. */
    T parse(String stored) {
        try {
            return parser.apply(stored);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Malformed value for setting " + name, e);
        }
    }

    String format(T value) {
        return formatter.apply(value);
    }

    /** Whether {@code value} is acceptable for this key. */
    boolean isValid(T value) {
        return !(value instanceof Integer number) || number >= 0;
    }

    @Override
    public String toString() {
        return name;
    }
}
