package com.gezgin.profile;

import com.gezgin.common.error.NotImplementedException;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Contract stubs of the profile operations (API_CONTRACT section 10, "Profile and settings").
 * Every operation answers NOT_IMPLEMENTED until P2-05 replaces the body; none is public, so
 * the deny-by-default check answers UNAUTHENTICATED to anonymous callers first.
 */
@Controller
class ProfileController {

    @QueryMapping
    Object user(@Argument String id, @Argument String username) {
        throw new NotImplementedException("user");
    }

    @QueryMapping
    List<Object> provinces() {
        throw new NotImplementedException("provinces");
    }

    @SchemaMapping(typeName = "Account", field = "profile")
    Object accountProfile(Object account) {
        throw new NotImplementedException("Account.profile");
    }

    @MutationMapping
    Object updateProfile(@Argument Object input) {
        throw new NotImplementedException("updateProfile");
    }

    @MutationMapping
    Object setProfilePrivacy(@Argument Object input) {
        throw new NotImplementedException("setProfilePrivacy");
    }

    @MutationMapping
    Object setHometown(@Argument Object input) {
        throw new NotImplementedException("setHometown");
    }

    @MutationMapping
    Object setSocialLinks(@Argument Object input) {
        throw new NotImplementedException("setSocialLinks");
    }

    @MutationMapping
    Object setLanguage(@Argument Object input) {
        throw new NotImplementedException("setLanguage");
    }
}
