package com.gezgin.profile;

import com.gezgin.common.i18n.Language;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * The help and legal texts, read once at startup from {@code static-pages/<slug>.<language>.txt} on the classpath
 * ({@code backend/src/main/resources/static-pages/}). Keeping them as versioned files means the owner replaces a text
 * with a plain file edit (HUMAN_TODO H-009) and every change is reviewed like code.
 *
 * <p>File format: header lines {@code title: ...} and {@code updated: <ISO instant>}, one blank line, then the plain
 * text body (paragraphs separated by a blank line, a paragraph starting with {@code # } is a heading). A missing
 * or malformed file stops the application at startup instead of failing at the first request.
 */
@Component
class StaticPages {

    /** One page in one language. */
    record Page(String title, String body, Instant updatedAt) {}

    private final Map<StaticPageSlug, Map<Language, Page>> pages = new EnumMap<>(StaticPageSlug.class);

    StaticPages(ResourceLoader resources) {
        for (StaticPageSlug slug : StaticPageSlug.values()) {
            Map<Language, Page> byLanguage = new EnumMap<>(Language.class);
            for (Language language : Language.values()) {
                byLanguage.put(language, load(resources, slug, language));
            }
            pages.put(slug, byLanguage);
        }
    }

    Page page(StaticPageSlug slug, Language language) {
        return pages.get(slug).get(language);
    }

    private static Page load(ResourceLoader resources, StaticPageSlug slug, Language language) {
        String name = "static-pages/" + slug.name().toLowerCase(Locale.ROOT).replace('_', '-') + "."
                + language.name().toLowerCase(Locale.ROOT) + ".txt";
        String text;
        try (InputStream in = resources.getResource("classpath:" + name).getInputStream()) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("Missing static page " + name, e);
        }
        return parse(name, text);
    }

    /** Parses the text of one page file; {@code name} is only used in messages. */
    static Page parse(String name, String text) {
        int split = text.indexOf("\n\n");
        if (split < 0) {
            throw new IllegalStateException("Static page " + name + " has no header");
        }
        String title = null;
        Instant updated = null;
        for (String line : text.substring(0, split).split("\n")) {
            if (line.startsWith("title:")) {
                title = line.substring("title:".length()).strip();
            } else if (line.startsWith("updated:")) {
                try {
                    updated = Instant.parse(line.substring("updated:".length()).strip());
                } catch (DateTimeParseException e) {
                    throw new IllegalStateException("Static page " + name + " has an invalid updated time", e);
                }
            }
        }
        String body = text.substring(split + 2).strip();
        if (title == null || title.isEmpty() || updated == null || body.isEmpty()) {
            throw new IllegalStateException("Static page " + name + " needs a title, an updated time and a body");
        }
        return new Page(title, body, updated);
    }
}
