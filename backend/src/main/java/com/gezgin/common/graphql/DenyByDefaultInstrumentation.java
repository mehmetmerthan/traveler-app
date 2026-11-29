package com.gezgin.common.graphql;

import com.gezgin.common.error.ForbiddenException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.security.AuthenticatedUser;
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
 * Deny by default at the GraphQL layer (API_CONTRACT section 3): every root Query and Mutation field requires an
 * authenticated principal unless it is declared with {@link PublicOperation}. An unauthenticated call fails with
 * {@code UNAUTHENTICATED} before the resolver runs. Introspection fields (starting with {@code __}) are governed by the
 * introspection setting.
 *
 * <p>Admin operations (BR-20.3): every root field whose name starts with {@value #ADMIN_PREFIX} also needs the role
 * {@value #ADMIN_ROLE}, decided here by the field name alone so a new admin field cannot be forgotten: an authenticated caller of
 * another role fails with {@code FORBIDDEN} before the resolver runs, and an admin field can never be public. The role is the
 * account's current role (the verifier reads it from the account row on every request, D-047), so a demoted, suspended or deleted
 * administrator loses access with the next request.
 */
@Component
class DenyByDefaultInstrumentation extends SimplePerformantInstrumentation {

    /** Root fields starting with this prefix are admin operations. */
    static final String ADMIN_PREFIX = "admin";
    static final String ADMIN_ROLE = "ADMIN";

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
        if (field.startsWith("__")) {
            return dataFetcher;
        }
        boolean admin = field.startsWith(ADMIN_PREFIX);
        if (!admin && publicOperations.isPublic(GraphQLTypeUtil.simplePrint(env.getParentType()), field)) {
            return dataFetcher;
        }
        return environment -> {
            AuthenticatedUser user = authenticated();
            if (user == null) {
                throw new UnauthenticatedException();
            }
            if (admin && !ADMIN_ROLE.equals(user.role())) {
                throw new ForbiddenException("Administrator role required");
            }
            return dataFetcher.get(environment);
        };
    }

    /** The verified principal, or null for an anonymous request. */
    private static AuthenticatedUser authenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return authentication.getPrincipal() instanceof AuthenticatedUser user ? user : null;
    }
}
