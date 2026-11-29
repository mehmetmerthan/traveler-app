package com.gezgin.common.security;

import com.gezgin.common.config.GezginProperties;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

/**
 * Stateless HTTP security. Only {@code /graphql} and the health endpoint are reachable without a token; the two media REST paths need one
 * and every other path is denied until a later task opens it deliberately. Authorization of
 * GraphQL operations happens one layer down (deny by default, see {@code DenyByDefaultInstrumentation}).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    JwtAccessTokenIssuer accessTokenIssuer(GezginProperties properties, Clock clock, Environment environment) {
        requireSigningKey(properties.token().secret(), environment);
        return new JwtAccessTokenIssuer(properties.token().secret(), properties.token().issuer(), clock);
    }

    /**
     * A blank signing key is allowed only in {@code dev} and {@code test}: elsewhere startup fails, so a deployment that
     * forgot {@code GEZGIN_TOKEN_SECRET} never runs with every sign-in broken (P6-02 MINOR-4, like {@code MediaUrls}).
     */
    static void requireSigningKey(String secret, Environment environment) {
        if ((secret == null || secret.isBlank()) && !environment.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException("gezgin.token.secret (environment variable GEZGIN_TOKEN_SECRET) must be set "
                    + "to a signing key of at least " + JwtAccessTokenVerifier.MIN_SECRET_BYTES + " bytes");
        }
    }

    /** Signature, issuer and expiry of the token, then the account and session state (D-047). */
    @Bean
    AccessTokenVerifier accessTokenVerifier(GezginProperties properties, Clock clock, SessionStateChecker sessions) {
        return new SessionCheckingTokenVerifier(
                new JwtAccessTokenVerifier(properties.token().secret(), properties.token().issuer(), clock), sessions);
    }

    /**
     * Declared so Spring Boot does not create its default in-memory user with a generated password.
     * Requests are authenticated by {@link BearerTokenFilter}, never by an authentication manager.
     */
    @Bean
    AuthenticationManager authenticationManager() {
        return authentication -> {
            throw new ProviderNotFoundException("Username and password authentication is not enabled");
        };
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccessTokenVerifier verifier, Environment environment)
            throws Exception {
        boolean dev = environment.acceptsProfiles(Profiles.of("dev"));
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(new ApiAuthenticationEntryPoint())
                        .accessDeniedHandler(new ApiAccessDeniedHandler()))
                .addFilterBefore(new BearerTokenFilter(verifier), BasicAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.POST, "/graphql").permitAll()
                        // The development tools page; the page itself is only served in the dev profile.
                        .requestMatchers(HttpMethod.GET, "/graphiql", "/graphiql/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        // Media REST (API_CONTRACT section 8): a bearer token is required for both paths. An anonymous call is
                        // refused here, before any multipart body is read, with a JSON 401 body (ApiAuthenticationEntryPoint).
                        .requestMatchers(HttpMethod.POST, "/api/media").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/media/files/*").authenticated();
                    if (dev) {
                        // The development clock control and job trigger (docs/ops/LOCAL_DEV.md): an administrator token even in
                        // dev. Outside dev this rule is not registered, so the path is denied like any other unknown path.
                        auth.requestMatchers("/dev/**").hasRole("ADMIN");
                    }
                    auth.anyRequest().denyAll();
                })
                .build();
    }
}
