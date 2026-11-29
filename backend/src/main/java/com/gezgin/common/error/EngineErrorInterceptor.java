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
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Gives every error that did not come from our own resolver a code from API_CONTRACT section 5.
 * These are requests rejected by graphql-java itself: syntax errors, schema validation errors,
 * invalid variables or literals, disabled introspection, and aborted executions (query depth or
 * complexity limits). All of them are {@code VALIDATION_FAILED}. Outside the dev profile the syntax, validation and
 * coercion errors carry one generic message and no locations, so an anonymous caller learns no type, field or argument
 * name (P6-02 MINOR-3); the dev profile keeps the standard text. Our own limit messages are kept (they name nothing).
 * Anything not recognised becomes {@code INTERNAL_ERROR} with a correlation id and no message.
 */
@Component
class EngineErrorInterceptor implements WebGraphQlInterceptor, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(EngineErrorInterceptor.class);
    /** The only text of an engine rejection outside the dev profile (ARCHITECTURE section 6). */
    static final String GENERIC_MESSAGE = "The request is not valid";

    private final boolean verbose;

    EngineErrorInterceptor(Environment environment) {
        this.verbose = environment.acceptsProfiles(Profiles.of("dev"));
    }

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

    private GraphQLError withCode(GraphQLError error) {
        if (isEngineRejection(error)) {
            boolean generic = !verbose && !isLimitAbort(error);
            var builder = GraphQlErrors.builder(ErrorCode.VALIDATION_FAILED,
                            generic ? GENERIC_MESSAGE : error.getMessage(), Map.of())
                    .errorType(error.getErrorType())
                    .path(error.getPath());
            if (!generic) {
                builder.locations(error.getLocations());
            }
            return builder.build();
        }
        String correlationId = CorrelationIdFilter.current();
        LOG.error("Unrecognised GraphQL error [correlationId={}] type={} message={}",
                correlationId, error.getErrorType(), error.getMessage());
        return GraphQlErrors.builder(ErrorCode.INTERNAL_ERROR, "Internal error",
                        Map.of("correlationId", correlationId))
                .path(error.getPath())
                .build();
    }

    /** Our own limit messages (depth, complexity, root fields) and the disabled-introspection notice name no schema element. */
    private static boolean isLimitAbort(GraphQLError error) {
        return error instanceof AbortExecutionException || error instanceof IntrospectionDisabledError
                || error.getErrorType() == ErrorType.ExecutionAborted;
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
