package com.gezgin.profile;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.i18n.Language;
import com.gezgin.identity.AccountDirectory;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * GraphQL inputs of the profile contract and their validation (D-046 limits, D-052). Validation collects every
 * violated rule, so the client can mark all wrong fields at once.
 */
final class ProfileInputs {

    static final int MAX_NAME = 50;
    static final int MAX_BIO = 160;
    static final int MAX_URL = 200;
    private static final Pattern USERNAME = Pattern.compile(AccountDirectory.USERNAME_REGEX);
    private static final Pattern PROVINCE_CODE = Pattern.compile("\\d{2}");

    private ProfileInputs() {}

    /** {@code UpdateProfileInput}: an omitted or null field is unchanged. */
    record UpdateProfileInput(
            String firstName,
            String lastName,
            String username,
            String bio,
            String avatarMediaId,
            Boolean clearAvatar,
            String coverMediaId,
            Boolean clearCover) {

        /** The same input with text normalized (names and bio trimmed, username trimmed and lowercased). */
        UpdateProfileInput normalized() {
            return new UpdateProfileInput(strip(firstName), strip(lastName),
                    username == null ? null : username.strip().toLowerCase(Locale.ROOT), strip(bio),
                    avatarMediaId, clearAvatar, coverMediaId, clearCover);
        }

        /** Checks a normalized input; throws {@code VALIDATION_FAILED} listing every violation. */
        void validate() {
            List<FieldViolation> violations = new ArrayList<>();
            name("firstName", firstName, violations);
            name("lastName", lastName, violations);
            if (username != null) {
                if (username.codePointCount(0, username.length()) > 64) {
                    violations.add(new FieldViolation("username", "Size"));
                } else if (!USERNAME.matcher(username).matches()) {
                    violations.add(new FieldViolation("username", "Pattern"));
                }
            }
            if (bio != null) {
                if (bio.codePointCount(0, bio.length()) > MAX_BIO) {
                    violations.add(new FieldViolation("bio", "Size"));
                } else if (hasNul(bio)) {
                    violations.add(new FieldViolation("bio", "InvalidCharacters"));
                }
            }
            if (avatarMediaId != null && Boolean.TRUE.equals(clearAvatar)) {
                violations.add(new FieldViolation("avatarMediaId", "Conflict"));
            }
            if (coverMediaId != null && Boolean.TRUE.equals(clearCover)) {
                violations.add(new FieldViolation("coverMediaId", "Conflict"));
            }
            throwIfAny(violations);
        }

        private static void name(String field, String value, List<FieldViolation> violations) {
            if (value == null) {
                return;
            }
            if (value.isEmpty()) {
                violations.add(new FieldViolation(field, "NotBlank"));
            } else if (value.codePointCount(0, value.length()) > MAX_NAME) {
                violations.add(new FieldViolation(field, "Size"));
            } else if (hasNul(value)) {
                violations.add(new FieldViolation(field, "InvalidCharacters"));
            }
        }
    }

    /** {@code SetProfilePrivacyInput}. */
    record SetProfilePrivacyInput(Boolean isPrivate) {}

    /** {@code SetHometownInput}: a null code clears the hometown. */
    record SetHometownInput(String provinceCode) {

        /** The code in the plate-code format, or {@code null} to clear. */
        String validCodeOrNull() {
            if (provinceCode == null) {
                return null;
            }
            String code = provinceCode.strip();
            if (!PROVINCE_CODE.matcher(code).matches()) {
                throw new ValidationFailedException("provinceCode", "Unknown");
            }
            return code;
        }
    }

    /** {@code SocialLinkInput}. */
    record SocialLinkInput(SocialPlatform platform, String url) {}

    /** {@code SetSocialLinksInput}: the complete new set. */
    record SetSocialLinksInput(List<SocialLinkInput> links) {

        /** Validates the set (D-052) and returns the links with trimmed URLs. */
        List<SocialLinkInput> validated() {
            List<FieldViolation> violations = new ArrayList<>();
            List<SocialLinkInput> result = new ArrayList<>();
            if (links == null) {
                throw new ValidationFailedException("links", "NotNull");
            }
            if (links.size() > SocialPlatform.values().length) {
                throw new ValidationFailedException("links", "Size");
            }
            Set<SocialPlatform> seen = EnumSet.noneOf(SocialPlatform.class);
            for (int i = 0; i < links.size(); i++) {
                SocialLinkInput link = links.get(i);
                if (link == null || link.platform() == null || link.url() == null) {
                    violations.add(new FieldViolation("links[" + i + "]", "NotNull"));
                    continue;
                }
                if (!seen.add(link.platform())) {
                    violations.add(new FieldViolation("links[" + i + "].platform", "Duplicate"));
                }
                String url = link.url().strip();
                String problem = urlProblem(url);
                if (problem != null) {
                    violations.add(new FieldViolation("links[" + i + "].url", problem));
                }
                result.add(new SocialLinkInput(link.platform(), url));
            }
            throwIfAny(violations);
            return List.copyOf(result);
        }

        /** The rule a URL breaks, or null: https only, a host, no credentials, no whitespace, at most 200 characters. */
        static String urlProblem(String url) {
            if (url.isEmpty()) {
                return "NotBlank";
            }
            if (url.codePointCount(0, url.length()) > MAX_URL) {
                return "Size";
            }
            for (int i = 0; i < url.length(); i++) {
                char c = url.charAt(i);
                if (Character.isWhitespace(c) || Character.isISOControl(c)) {
                    return "Whitespace";
                }
            }
            try {
                URI uri = new URI(url);
                if (!"https".equalsIgnoreCase(uri.getScheme())) {
                    return "Scheme";
                }
                if (uri.getUserInfo() != null) {
                    return "Credentials";
                }
                if (uri.getHost() == null || uri.getHost().isEmpty()) {
                    return "Host";
                }
            } catch (URISyntaxException e) {
                return "Format";
            }
            return null;
        }
    }

    /** {@code SetLanguageInput}. */
    record SetLanguageInput(Language language) {}

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    private static boolean hasNul(String value) {
        return value.indexOf(0) >= 0;
    }

    private static void throwIfAny(List<FieldViolation> violations) {
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
    }
}
