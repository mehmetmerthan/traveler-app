package com.gezgin.identity;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.common.graphql.PublicOperation;
import java.util.Map;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of the identity contract (P2-01). Every operation answers {@code NOT_IMPLEMENTED}
 * until P2-02 replaces the bodies; the public/authenticated split is already final (API_CONTRACT
 * section 3). Arguments are untyped here on purpose: P2-02 introduces the typed inputs.
 */
@Controller
class IdentityController {

    @QueryMapping
    Object me() {
        throw new NotImplementedException("me");
    }

    @PublicOperation
    @MutationMapping
    Object register(@Argument Map<String, Object> input) {
        throw new NotImplementedException("register");
    }

    @PublicOperation
    @MutationMapping
    Object verifyEmail(@Argument Map<String, Object> input) {
        throw new NotImplementedException("verifyEmail");
    }

    @PublicOperation
    @MutationMapping
    Object resendVerificationCode(@Argument Map<String, Object> input) {
        throw new NotImplementedException("resendVerificationCode");
    }

    @PublicOperation
    @MutationMapping
    Object login(@Argument Map<String, Object> input) {
        throw new NotImplementedException("login");
    }

    @PublicOperation
    @MutationMapping
    Object refreshSession(@Argument Map<String, Object> input) {
        throw new NotImplementedException("refreshSession");
    }

    @MutationMapping
    Object logout(@Argument Map<String, Object> input) {
        throw new NotImplementedException("logout");
    }

    @PublicOperation
    @MutationMapping
    Object requestPasswordReset(@Argument Map<String, Object> input) {
        throw new NotImplementedException("requestPasswordReset");
    }

    @PublicOperation
    @MutationMapping
    Object resetPassword(@Argument Map<String, Object> input) {
        throw new NotImplementedException("resetPassword");
    }

    @MutationMapping
    Object changePassword(@Argument Map<String, Object> input) {
        throw new NotImplementedException("changePassword");
    }

    @MutationMapping
    Object deleteAccount(@Argument Map<String, Object> input) {
        throw new NotImplementedException("deleteAccount");
    }
}
