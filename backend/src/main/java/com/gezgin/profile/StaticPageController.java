package com.gezgin.profile;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.common.graphql.PublicOperation;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Contract stub of {@code staticPage}. Public: the legal texts must be readable before registration.
 */
@Controller
class StaticPageController {

    @PublicOperation
    @QueryMapping
    Object staticPage(@Argument String slug) {
        throw new NotImplementedException("staticPage");
    }
}
