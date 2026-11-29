package com.gezgin.profile;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.security.CurrentUser;
import com.gezgin.identity.Payloads.AccountView;
import com.gezgin.profile.ProfileInputs.SetHometownInput;
import com.gezgin.profile.ProfileInputs.SetLanguageInput;
import com.gezgin.profile.ProfileInputs.SetProfilePrivacyInput;
import com.gezgin.profile.ProfileInputs.SetSocialLinksInput;
import com.gezgin.profile.ProfileInputs.UpdateProfileInput;
import com.gezgin.profile.ProfileViews.ProfilePayload;
import com.gezgin.profile.ProfileViews.ProvinceView;
import com.gezgin.profile.ProfileViews.SocialLinkView;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.social.ViewerRelationship;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the profile contract (API_CONTRACT section 10, "Profile and settings"). Thin by design: the rules are in
 * {@link ProfileService}, every visibility decision in the social module's policy. All operations need a signed-in user.
 */
@Controller
class ProfileController {

    private final ProfileService profiles;

    ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    /** Exactly one of {@code id} and {@code username}; an unknown, suspended or hidden user is NOT_FOUND. */
    @QueryMapping
    UserView user(@Argument String id, @Argument String username) {
        if ((id == null) == (username == null)) {
            throw new ValidationFailedException("id", "ExactlyOneOfIdAndUsername");
        }
        UUID viewer = CurrentUser.require().userId();
        UUID target = id != null ? parse(id) : profiles.idOfUsername(username)
                .orElseThrow(() -> new NotFoundException("No such user"));
        return profiles.require(viewer, target);
    }

    @QueryMapping
    List<ProvinceView> provinces() {
        return profiles.provinces();
    }

    /**
     * The profile of an account, as its owner sees it. An {@code Account} is only ever produced for its owner, so the
     * viewer is the account itself (this also holds inside the payload of {@code login}).
     */
    @SchemaMapping(typeName = "Account", field = "profile")
    UserView accountProfile(AccountView account) {
        return profiles.own(account.id());
    }

    @SchemaMapping(typeName = "User", field = "viewerRelationship")
    ViewerRelationship viewerRelationship(UserView user) {
        return user.visibility().relationship();
    }

    @SchemaMapping(typeName = "User", field = "isContentHidden")
    boolean isContentHidden(UserView user) {
        return user.visibility().contentHidden();
    }

    /** {@code User.followsViewer}: the policy's reverse edge, read together with the rest of the decision. */
    @SchemaMapping(typeName = "User", field = "followsViewer")
    boolean followsViewer(UserView user) {
        return user.visibility().followsViewer();
    }

    /** {@code User.hasRequestedViewer}: the policy's reverse request, read together with the rest of the decision. */
    @SchemaMapping(typeName = "User", field = "hasRequestedViewer")
    boolean hasRequestedViewer(UserView user) {
        return user.visibility().hasRequestedViewer();
    }

    /** One read of the links for every user of the response (P6-02 MINOR-6): the statements do not grow with a page. */
    @BatchMapping(typeName = "User", field = "socialLinks")
    Map<UserView, List<SocialLinkView>> socialLinks(List<UserView> users) {
        return profiles.socialLinks(users);
    }

    @MutationMapping
    ProfilePayload updateProfile(@Argument UpdateProfileInput input) {
        return profiles.updateProfile(CurrentUser.require().userId(), input);
    }

    @MutationMapping
    ProfilePayload setProfilePrivacy(@Argument SetProfilePrivacyInput input) {
        return profiles.setPrivacy(CurrentUser.require().userId(), input);
    }

    @MutationMapping
    ProfilePayload setHometown(@Argument SetHometownInput input) {
        return profiles.setHometown(CurrentUser.require().userId(), input);
    }

    @MutationMapping
    ProfilePayload setSocialLinks(@Argument SetSocialLinksInput input) {
        return profiles.setSocialLinks(CurrentUser.require().userId(), input);
    }

    @MutationMapping
    ProfilePayload setLanguage(@Argument SetLanguageInput input) {
        return profiles.setLanguage(CurrentUser.require().userId(), input);
    }

    private static UUID parse(String id) {
        try {
            return UUID.fromString(id.strip());
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("id", "Format");
        }
    }
}
