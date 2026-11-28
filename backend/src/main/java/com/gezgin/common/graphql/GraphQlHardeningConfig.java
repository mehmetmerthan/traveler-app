package com.gezgin.common.graphql;

import com.gezgin.common.config.GezginProperties;
import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Query depth and complexity limits (ARCHITECTURE section 6). Limits come from configuration
 * ({@code gezgin.graphql.*}). Introspection and GraphiQL are switched on only by the
 * {@code dev} profile (see {@code application-dev.yml}).
 */
@Configuration(proxyBeanMethods = false)
class GraphQlHardeningConfig {

    @Bean
    MaxQueryDepthInstrumentation maxQueryDepthInstrumentation(GezginProperties properties) {
        return new MaxQueryDepthInstrumentation(properties.graphql().maxDepth());
    }

    @Bean
    MaxQueryComplexityInstrumentation maxQueryComplexityInstrumentation(GezginProperties properties) {
        return new MaxQueryComplexityInstrumentation(properties.graphql().maxComplexity());
    }
}
