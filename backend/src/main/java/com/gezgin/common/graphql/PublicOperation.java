package com.gezgin.common.graphql;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a root Query or Mutation controller method (one annotated with
 * {@code @QueryMapping} or {@code @MutationMapping}) as reachable without a token.
 *
 * <p>Every root field without this annotation requires an authenticated principal
 * (deny by default, API_CONTRACT section 3). This annotation is the only place where public
 * operations are declared.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface PublicOperation {}
