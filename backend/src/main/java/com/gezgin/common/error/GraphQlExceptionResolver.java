package com.gezgin.common.error;

import com.gezgin.common.web.CorrelationIdFilter;
import graphql.GraphQLError;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;

/**
 * The one place where exceptions thrown while resolving a field become GraphQL errors
 * (ARCHITECTURE section 3.3, API_CONTRACT section 5).
 *
 * <ul>
 *   <li>{@link GezginException}: its code and details;
 *   <li>Bean Validation failures: {@code VALIDATION_FAILED} with {@code fields: [{field, rule}]};
 *   <li>anything else: {@code INTERNAL_ERROR} with only a correlation id. The cause is logged here
 *       with that id and never reaches the client.
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger LOG = LoggerFactory.getLogger(GraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof GezginException e) {
            return GraphQlErrors.of(e.code(), messageFor(e), e.details(), env);
        }
        if (ex instanceof ConstraintViolationException e) {
            return validationFailed(fieldsOf(e), env);
        }
        if (ex instanceof BindException e) {
            return validationFailed(fieldsOf(e), env);
        }
        return internalError(ex, env);
    }

    private static String messageFor(GezginException e) {
        return e.code() == ErrorCode.INTERNAL_ERROR ? "Internal error" : e.getMessage();
    }

    private static GraphQLError internalError(Throwable ex, DataFetchingEnvironment env) {
        String correlationId = CorrelationIdFilter.current();
        LOG.error("Unhandled exception resolving {} [correlationId={}]",
                env.getExecutionStepInfo().getPath(), correlationId, ex);
        return GraphQlErrors.of(ErrorCode.INTERNAL_ERROR, "Internal error",
                Map.of("correlationId", correlationId), env);
    }

    private static GraphQLError validationFailed(List<Map<String, String>> fields, DataFetchingEnvironment env) {
        return GraphQlErrors.of(ErrorCode.VALIDATION_FAILED, "Input validation failed",
                Map.of("fields", fields), env);
    }

    private static List<Map<String, String>> fieldsOf(ConstraintViolationException e) {
        List<Map<String, String>> fields = new ArrayList<>();
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            fields.add(Map.of("field", fieldName(violation.getPropertyPath()),
                    "rule", violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()));
        }
        return sorted(fields);
    }

    /** The input property path without the method and parameter nodes of method validation. */
    private static String fieldName(Path path) {
        List<String> names = new ArrayList<>();
        String last = "";
        for (Path.Node node : path) {
            last = node.getName() == null ? last : node.getName();
            switch (node.getKind()) {
                case METHOD, PARAMETER, CONSTRUCTOR, RETURN_VALUE, CROSS_PARAMETER -> { }
                default -> names.add(node.getName());
            }
        }
        return names.isEmpty() ? last : String.join(".", names);
    }

    private static List<Map<String, String>> fieldsOf(BindException e) {
        List<Map<String, String>> fields = new ArrayList<>();
        e.getFieldErrors().forEach((FieldError error) ->
                fields.add(Map.of("field", error.getField(), "rule", String.valueOf(error.getCode()))));
        e.getGlobalErrors().forEach(error ->
                fields.add(Map.of("field", error.getObjectName(), "rule", String.valueOf(error.getCode()))));
        return sorted(fields);
    }

    /** Stable order so responses and tests do not depend on set iteration order. */
    private static List<Map<String, String>> sorted(List<Map<String, String>> fields) {
        fields.sort((a, b) -> (a.get("field") + a.get("rule")).compareTo(b.get("field") + b.get("rule")));
        return List.copyOf(fields);
    }
}
