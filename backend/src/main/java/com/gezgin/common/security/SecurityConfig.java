package com.gezgin.common.security;

import com.gezgin.common.config.GezginProperties;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

/**
 * Stateless HTTP security. Only {@code /graphql}, the health endpoint and the media REST paths
 * (which answer 401 themselves) are reachable without a token; every other path is denied until a later task opens it deliberately. Authorization of
 * GraphQL operations happens one layer down (deny by default, see {@code DenyByDefaultInstrumentation}).
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    JwtAccessTokenIssuer accessTokenIssuer(GezginProperties properties, Clock clock) {
        return new JwtAccessTokenIssuer(properties.token().secret(), properties.token().issuer(), clock);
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
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccessTokenVerifier verifier) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(new BearerTokenFilter(verifier), BasicAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/graphql").permitAll()
                        // The development tools page; the page itself is only served in the dev profile.
                        .requestMatchers(HttpMethod.GET, "/graphiql", "/graphiql/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        // Media REST (API_CONTRACT section 8). Open at the chain so the controller answers with the
                        // JSON error body the contract defines (401 UNAUTHENTICATED without a token).
                        .requestMatchers(HttpMethod.POST, "/api/media").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/media/files/*").permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}
