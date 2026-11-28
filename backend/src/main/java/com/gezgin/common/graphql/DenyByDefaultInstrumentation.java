package com.gezgin.common.graphql;

import com.gezgin.common.error.UnauthenticatedException;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationFieldFetchParameters;
import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.GraphQLTypeUtil;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Deny by default at the GraphQL layer (API_CONTRACT section 3): every root Query and Mutation
 * field requires an authenticated principal unless it is declared with {@link PublicOperation}.
 * An unauthenticated call fails with {@code UNAUTHENTICATED} before the resolver runs.
 * Introspection fields (starting with {@code __}) are governed by the introspection setting.
 */
@Component
class DenyByDefaultInstrumentation extends SimplePerformantInstrumentation {

    private static final int ROOT_FIELD_PATH_LEVEL = 1;

    private final PublicOperations publicOperations;

    DenyByDefaultInstrumentation(PublicOperations publicOperations) {
        this.publicOperations = publicOperations;
    }

    @Override
    public DataFetcher<?> instrumentDataFetcher(
            DataFetcher<?> dataFetcher, InstrumentationFieldFetchParameters parameters, InstrumentationState state) {
        DataFetchingEnvironment env = parameters.getEnvironment();
        if (env.getExecutionStepInfo().getPath().getLevel() != ROOT_FIELD_PATH_LEVEL) {
            return dataFetcher;
        }
        String field = env.getField().getName();
        if (field.startsWith("__") || publicOperations.isPublic(GraphQLTypeUtil.simplePrint(env.getParentType()), field)) {
            return dataFetcher;
        }
        return environment -> {
            if (!isAuthenticated()) {
                throw new UnauthenticatedException();
            }
            return dataFetcher.get(environment);
        };
    }

    private static boolean isAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
