package com.gezgin.common.graphql;

import com.gezgin.common.error.ValidationFailedException;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationFieldFetchParameters;
import graphql.schema.DataFetcher;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The one shared check for every free-text input (captions, comments, names, bio, feedback, links, search text, ...): a
 * string argument that contains a control character is {@code VALIDATION_FAILED} with {@code fields: [{field, rule:
 * "Characters"}]}, where {@code field} is the name of the offending input field or argument. Forbidden are U+0000 (PostgreSQL
 * cannot store it in text, so it would otherwise surface as {@code INTERNAL_ERROR}) and the other C0 controls and DEL
 * (U+0001 to U+0008, U+000B, U+000C, U+000E to U+001F, U+007F). Tab, line feed and carriage return are allowed (multi-line
 * captions, bios and comments). Runs for root fields before the resolver, so no resolver or stored column sees such text.
 */
@Component
class ControlCharactersInstrumentation extends SimplePerformantInstrumentation {

    static final String RULE = "Characters";

    @Override
    public DataFetcher<?> instrumentDataFetcher(
            DataFetcher<?> dataFetcher, InstrumentationFieldFetchParameters parameters, InstrumentationState state) {
        if (parameters.getEnvironment().getExecutionStepInfo().getPath().getLevel() != 1) {
            return dataFetcher;
        }
        return environment -> {
            for (Map.Entry<String, Object> argument : environment.getArguments().entrySet()) {
                check(argument.getKey(), argument.getValue());
            }
            return dataFetcher.get(environment);
        };
    }

    private static void check(String name, Object value) {
        if (value instanceof String text) {
            if (hasControlCharacter(text)) {
                throw new ValidationFailedException(name, RULE);
            }
        } else if (value instanceof Map<?, ?> map) {
            map.forEach((key, inner) -> check(String.valueOf(key), inner));
        } else if (value instanceof Collection<?> list) {
            list.forEach(inner -> check(name, inner));
        }
    }

    static boolean hasControlCharacter(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c < 0x20 && c != '\t' && c != '\n' && c != '\r') || c == 0x7F) {
                return true;
            }
        }
        return false;
    }
}
