package com.gezgin.common.graphql;

import com.gezgin.common.config.GezginProperties;
import graphql.ExecutionResult;
import graphql.execution.AbortExecutionException;
import graphql.execution.ExecutionContext;
import graphql.execution.instrumentation.InstrumentationContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationExecuteOperationParameters;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Limits the number of root fields of one operation, aliases counted individually (ARCHITECTURE
 * section 6). Without it a single request could repeat an expensive or rate-limited root field
 * hundreds of times through aliases. Configured with {@code gezgin.graphql.max-root-fields}
 * (default 10, through {@code GezginProperties}); a larger operation is aborted and answered with {@code VALIDATION_FAILED}.
 */
@Component
class MaxRootFieldsInstrumentation extends SimplePerformantInstrumentation {

    private final int maxRootFields;

    MaxRootFieldsInstrumentation(GezginProperties properties) {
        this.maxRootFields = properties.graphql().maxRootFields();
    }

    @Override
    public InstrumentationContext<ExecutionResult> beginExecuteOperation(
            InstrumentationExecuteOperationParameters parameters, InstrumentationState state) {
        ExecutionContext context = parameters.getExecutionContext();
        int count = count(context.getOperationDefinition().getSelectionSet(), context, new HashSet<>());
        if (count > maxRootFields) {
            throw new AbortExecutionException("Operation has " + count + " root fields; the limit is " + maxRootFields);
        }
        return super.beginExecuteOperation(parameters, state);
    }

    private int count(SelectionSet selectionSet, ExecutionContext context, Set<String> visitedFragments) {
        if (selectionSet == null) {
            return 0;
        }
        int total = 0;
        for (Selection<?> selection : selectionSet.getSelections()) {
            if (selection instanceof Field field) {
                // Introspection fields (__typename, __schema) are counted like any other root field.
                total += field.getName() == null ? 0 : 1;
            } else if (selection instanceof InlineFragment inline) {
                total += count(inline.getSelectionSet(), context, visitedFragments);
            } else if (selection instanceof FragmentSpread spread && visitedFragments.add(spread.getName())) {
                FragmentDefinition fragment = context.getFragmentsByName().get(spread.getName());
                if (fragment != null) {
                    total += count(fragment.getSelectionSet(), context, visitedFragments);
                }
            }
        }
        return total;
    }
}
