package com.gezgin.common.graphql;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import org.springframework.util.ClassUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

/**
 * The single registry of public root operations: every {@code @QueryMapping} or
 * {@code @MutationMapping} controller method annotated with {@link PublicOperation}.
 * Everything else at the root requires authentication.
 */
@Component
public class PublicOperations {

    private final Set<String> publicFields = new HashSet<>();

    PublicOperations(ListableBeanFactory beans) {
        for (String beanName : beans.getBeanNamesForAnnotation(Controller.class)) {
            Class<?> type = beans.getType(beanName);
            if (type == null) {
                continue;
            }
            Class<?> userClass = ClassUtils.getUserClass(type);
            MethodIntrospector.selectMethods(userClass, (ReflectionUtils.MethodFilter) method ->
                    AnnotatedElementUtils.hasAnnotation(method, PublicOperation.class))
                    .forEach(method -> publicFields.add(coordinates(method)));
        }
    }

    /** Whether the root field {@code parentType.field} may be called without a token. */
    public boolean isPublic(String parentType, String field) {
        return publicFields.contains(parentType + "." + field);
    }

    private static String coordinates(Method method) {
        QueryMapping query = AnnotatedElementUtils.findMergedAnnotation(method, QueryMapping.class);
        if (query != null) {
            return "Query." + fieldName(query.name(), method);
        }
        MutationMapping mutation = AnnotatedElementUtils.findMergedAnnotation(method, MutationMapping.class);
        if (mutation != null) {
            return "Mutation." + fieldName(mutation.name(), method);
        }
        throw new IllegalStateException("@PublicOperation is only valid on @QueryMapping or @MutationMapping methods: "
                + method);
    }

    private static String fieldName(String declared, Method method) {
        return StringUtils.hasText(declared) ? declared : method.getName();
    }
}
