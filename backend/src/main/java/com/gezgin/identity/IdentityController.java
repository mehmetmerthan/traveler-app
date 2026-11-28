package com.gezgin.identity;

import com.gezgin.common.graphql.PublicOperation;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.identity.IdentityInputs.ChangePasswordInput;
import com.gezgin.identity.IdentityInputs.DeleteAccountInput;
import com.gezgin.identity.IdentityInputs.LoginInput;
import com.gezgin.identity.IdentityInputs.LogoutInput;
import com.gezgin.identity.IdentityInputs.RefreshSessionInput;
import com.gezgin.identity.IdentityInputs.RegisterInput;
import com.gezgin.identity.IdentityInputs.RequestPasswordResetInput;
import com.gezgin.identity.IdentityInputs.ResendVerificationCodeInput;
import com.gezgin.identity.IdentityInputs.ResetPasswordInput;
import com.gezgin.identity.IdentityInputs.VerifyEmailInput;
import com.gezgin.identity.Payloads.AccountView;
import com.gezgin.identity.Payloads.AuthPayload;
import com.gezgin.identity.Payloads.CodeRequestPayload;
import com.gezgin.identity.Payloads.SuccessPayload;
import jakarta.validation.Valid;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

/**
 * Resolvers of the identity contract (API_CONTRACT section 10, "Identity"). Thin by design: input
 * validation here, every rule in the services. The public/authenticated split is declared with
 * {@link PublicOperation}; everything else requires a signed-in caller.
 */
@Controller
@Validated
class IdentityController {

    private final RegistrationService registration;
    private final AuthService auth;

    IdentityController(RegistrationService registration, AuthService auth) {
        this.registration = registration;
        this.auth = auth;
    }

    @QueryMapping
    AccountView me() {
        return auth.me(CurrentUser.require());
    }

    @PublicOperation
    @MutationMapping
    CodeRequestPayload register(@Argument @Valid RegisterInput input) {
        return registration.register(input);
    }

    @PublicOperation
    @MutationMapping
    AuthPayload verifyEmail(@Argument @Valid VerifyEmailInput input) {
        return auth.verifyEmail(input);
    }

    @PublicOperation
    @MutationMapping
    CodeRequestPayload resendVerificationCode(@Argument @Valid ResendVerificationCodeInput input) {
        return registration.resendVerificationCode(input.email());
    }

    @PublicOperation
    @MutationMapping
    AuthPayload login(@Argument @Valid LoginInput input) {
        return auth.login(input);
    }

    @PublicOperation
    @MutationMapping
    AuthPayload refreshSession(@Argument @Valid RefreshSessionInput input) {
        return auth.refreshSession(input);
    }

    @MutationMapping
    SuccessPayload logout(@Argument @Valid LogoutInput input) {
        return auth.logout(CurrentUser.require(), input);
    }

    @PublicOperation
    @MutationMapping
    CodeRequestPayload requestPasswordReset(@Argument @Valid RequestPasswordResetInput input) {
        return registration.requestPasswordReset(input.email());
    }

    @PublicOperation
    @MutationMapping
    AuthPayload resetPassword(@Argument @Valid ResetPasswordInput input) {
        return auth.resetPassword(input);
    }

    @MutationMapping
    SuccessPayload changePassword(@Argument @Valid ChangePasswordInput input) {
        return auth.changePassword(CurrentUser.require(), input);
    }

    @MutationMapping
    SuccessPayload deleteAccount(@Argument @Valid DeleteAccountInput input) {
        return auth.deleteAccount(CurrentUser.require(), input);
    }
}
