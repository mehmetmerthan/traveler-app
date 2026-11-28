package com.gezgin.common.error;

import com.gezgin.common.web.CorrelationIdFilter;
import graphql.ErrorClassification;
import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.execution.AbortExecutionException;
import graphql.introspection.IntrospectionDisabledError;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Gives every error that did not come from our own resolver a code from API_CONTRACT section 5.
 * These are requests rejected by graphql-java itself: syntax errors, schema validation errors,
 * invalid variables or literals, disabled introspection, and aborted executions (query depth or
 * complexity limits). All of
 * them are {@code VALIDATION_FAILED} (the standard message and locations are kept). Anything not
 * recognised becomes {@code INTERNAL_ERROR} with a correlation id and no message.
 */
@Component
class EngineErrorInterceptor implements WebGraphQlInterceptor, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(EngineErrorInterceptor.class);

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        return chain.next(request).map(response -> {
            List<GraphQLError> errors = response.getExecutionResult().getErrors();
            if (errors.stream().allMatch(EngineErrorInterceptor::hasCode)) {
                return response;
            }
            List<GraphQLError> mapped = new ArrayList<>(errors.size());
            for (GraphQLError error : errors) {
                mapped.add(hasCode(error) ? error : withCode(error));
            }
            return response.transform(builder -> builder.errors(mapped));
        });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private static boolean hasCode(GraphQLError error) {
        return error.getExtensions() != null && error.getExtensions().containsKey("code");
    }

    private static GraphQLError withCode(GraphQLError error) {
        if (isEngineRejection(error)) {
            return GraphQlErrors.builder(ErrorCode.VALIDATION_FAILED, error.getMessage(), Map.of())
                    .errorType(error.getErrorType())
                    .locations(error.getLocations())
                    .path(error.getPath())
                    .build();
        }
        String correlationId = CorrelationIdFilter.current();
        LOG.error("Unrecognised GraphQL error [correlationId={}] type={} message={}",
                correlationId, error.getErrorType(), error.getMessage());
        return GraphQlErrors.builder(ErrorCode.INTERNAL_ERROR, "Internal error",
                        Map.of("correlationId", correlationId))
                .path(error.getPath())
                .build();
    }

    private static boolean isEngineRejection(GraphQLError error) {
        ErrorClassification type = error.getErrorType();
        return error instanceof AbortExecutionException
                || error instanceof IntrospectionDisabledError
                || type == ErrorType.InvalidSyntax
                || type == ErrorType.ValidationError
                || type == ErrorType.OperationNotSupported
                || type == ErrorType.ExecutionAborted;
    }
}
