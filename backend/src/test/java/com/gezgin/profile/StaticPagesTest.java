package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.i18n.Language;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

/** The startup validation of the static page files (D-052): a bad file stops the application with a clear message. */
class StaticPagesTest {

    private static final String GOOD = "title: Help\nupdated: 2026-11-28T22:00:00Z\n\n# Heading\n\nBody.";

    @Test
    void aWellFormedFileIsParsed() {
        StaticPages.Page page = StaticPages.parse("x", GOOD);

        assertThat(page.title()).isEqualTo("Help");
        assertThat(page.updatedAt()).isEqualTo(Instant.parse("2026-11-28T22:00:00Z"));
        assertThat(page.body()).isEqualTo("# Heading\n\nBody.");
    }

    @Test
    void badFilesFailWithTheFileNameInTheMessage() {
        String[] bad = {
            "title: Help\nupdated: 2026-11-28T22:00:00Z",
            "no header at all, just text",
            "title: Help\nupdated: 2026-11-28T22:00:00Z\n\n   \n",
            "title: Help\nupdated: yesterday\n\nBody.",
            "title: Help\n\nBody.",
            "updated: 2026-11-28T22:00:00Z\n\nBody.",
            "title:   \nupdated: 2026-11-28T22:00:00Z\n\nBody."};

        for (String text : bad) {
            assertThatThrownBy(() -> StaticPages.parse("static-pages/x.tr.txt", text)).as(text)
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("static-pages/x.tr.txt");
        }
    }

    @Test
    void aMissingFileStopsStartup() {
        DefaultResourceLoader empty = new DefaultResourceLoader() {
            @Override
            public Resource getResource(String location) {
                return new ClassPathResource("no-such-folder/" + location.replace("classpath:", ""));
            }
        };

        assertThatThrownBy(() -> new StaticPages(empty)).hasMessageContaining("Missing static page");
    }

    @Test
    void theShippedFilesAllLoadInBothLanguages() {
        StaticPages pages = new StaticPages(new DefaultResourceLoader());

        for (StaticPageSlug slug : StaticPageSlug.values()) {
            for (Language language : Language.values()) {
                assertThat(pages.page(slug, language).body()).isNotBlank();
            }
        }
    }
}
