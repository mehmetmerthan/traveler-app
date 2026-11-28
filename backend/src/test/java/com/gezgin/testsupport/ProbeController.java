package com.gezgin.testsupport;

import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.NotImplementedException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.graphql.PublicOperation;
import com.gezgin.common.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

/** Test-only resolvers for the probe schema; registered only in the {@code probe} profile. */
@Controller
@Profile("probe")
@Validated
class ProbeController {

    record ProbeInput(@NotBlank String name, @Min(18) int age) {}

    record ProbeNode(String value, ProbeNode child) {}

    @QueryMapping
    String protectedPing() {
        return "protected-pong";
    }

    @QueryMapping
    String whoAmI() {
        AuthenticatedUser user = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return user.userId().toString();
    }

    @PublicOperation
    @QueryMapping
    String publicProbe() {
        return "public-pong";
    }

    @PublicOperation
    @QueryMapping
    String typedError() {
        throw new NotFoundException("probe target is hidden");
    }

    @PublicOperation
    @QueryMapping
    String rateLimited() {
        throw new RateLimitedException(30);
    }

    @PublicOperation
    @QueryMapping
    String notImplemented() {
        throw new NotImplementedException("notImplemented");
    }

    @PublicOperation
    @QueryMapping
    String explode() {
        throw new RuntimeException("secret detail");
    }

    @PublicOperation
    @QueryMapping
    ProbeNode tree() {
        ProbeNode node = new ProbeNode("leaf", null);
        for (int i = 0; i < 30; i++) {
            node = new ProbeNode("n" + i, node);
        }
        return node;
    }

    @PublicOperation
    @QueryMapping
    String validationFailure(@Argument @Valid ProbeInput input) {
        return input.name();
    }

    @PublicOperation
    @QueryMapping
    Instant echoTime(@Argument Instant at) {
        return at;
    }

    @MutationMapping
    String protectedMutation() {
        return "protected-mutation";
    }

    @PublicOperation
    @MutationMapping
    String publicMutation() {
        return "public-mutation";
    }
}
