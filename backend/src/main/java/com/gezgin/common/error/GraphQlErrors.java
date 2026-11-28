package com.gezgin.common.error;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.graphql.execution.ErrorType;

/** Builds GraphQL errors in the shape of API_CONTRACT section 5. */
final class GraphQlErrors {

    private GraphQlErrors() {}

    static GraphqlErrorBuilder<?> builder(ErrorCode code, String message, Map<String, Object> details) {
        Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put("code", code.name());
        extensions.putAll(details);
        return GraphqlErrorBuilder.newError().message(message).errorType(classify(code)).extensions(extensions);
    }

    static GraphQLError of(
            ErrorCode code, String message, Map<String, Object> details, DataFetchingEnvironment environment) {
        return builder(code, message, details).path(environment.getExecutionStepInfo().getPath())
                .location(environment.getField().getSourceLocation()).build();
    }

    /** The coarse Spring classification; clients rely on {@code extensions.code}, not on this. */
    private static ErrorType classify(ErrorCode code) {
        return switch (code) {
            case UNAUTHENTICATED -> ErrorType.UNAUTHORIZED;
            case FORBIDDEN, ACCOUNT_SUSPENDED -> ErrorType.FORBIDDEN;
            case NOT_FOUND, PLACE_NOT_FOUND -> ErrorType.NOT_FOUND;
            case INTERNAL_ERROR, NOT_IMPLEMENTED -> ErrorType.INTERNAL_ERROR;
            default -> ErrorType.BAD_REQUEST;
        };
    }
}
