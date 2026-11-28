package com.gezgin.profile;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.graphql.PublicOperation;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.profile.StaticPages.Page;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolver of {@code staticPage}. Public: the legal texts must be readable before registration. The language is the
 * first supported one in {@code Accept-Language}; without one the default language (Turkish) is used.
 */
@Controller
class StaticPageController {

    /** {@code StaticPage}. */
    record StaticPageView(StaticPageSlug slug, String title, String body, Instant updatedAt) {}

    private final StaticPages pages;
    private final GezginProperties properties;

    StaticPageController(StaticPages pages, GezginProperties properties) {
        this.pages = pages;
        this.properties = properties;
    }

    @PublicOperation
    @QueryMapping
    StaticPageView staticPage(@Argument StaticPageSlug slug) {
        Page page = pages.page(slug, ClientRequest.preferredLanguage().orElse(properties.defaultLanguage()));
        return new StaticPageView(slug, page.title(), page.body(), page.updatedAt());
    }
}
