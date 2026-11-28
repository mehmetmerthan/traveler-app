package com.gezgin.common.error;

import java.util.List;
import java.util.Map;

/** Input violates a rule: {@code VALIDATION_FAILED} with {@code fields: [{field, rule}]}. */
public class ValidationFailedException extends GezginException {

    /** One violated rule: the input field and a stable rule name such as {@code NotBlank}. */
    public record FieldViolation(String field, String rule) {}

    public ValidationFailedException(List<FieldViolation> violations) {
        super(ErrorCode.VALIDATION_FAILED, "Input validation failed",
                Map.of("fields", violations.stream()
                        .map(v -> Map.of("field", v.field(), "rule", v.rule()))
                        .toList()));
    }

    public ValidationFailedException(String field, String rule) {
        this(List.of(new FieldViolation(field, rule)));
    }
}
