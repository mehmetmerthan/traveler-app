package com.gezgin.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.mail.MailMessage;
import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLInputObjectField;
import graphql.schema.GraphQLInputObjectType;
import graphql.schema.GraphQLInputType;
import graphql.schema.GraphQLList;
import graphql.schema.GraphQLNonNull;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLScalarType;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;

/** Documents and fixtures shared by the admin integration tests (P6-01). */
abstract class AdminTestBase extends MediaTestBase {

    static final double ISTANBUL_LAT = 41.0000;
    static final double ISTANBUL_LNG = 29.0000;
    private static final Pattern SIX_DIGITS = Pattern.compile("\\b\\d{6}\\b");

    TestUser admin;

    @BeforeEach
    void createAdministrator() {
        admin = createSignedInUser("ADMIN");
    }

    // ---- requests ---------------------------------------------------------------------------------

    /** A token valid now for the user; the role claim is irrelevant (the account decides, D-047). */
    String token(TestUser user) {
        return freshToken(user);
    }

    /** An anonymous call. */
    GraphQlResponse graphql(String document, Map<String, ?> variables) {
        return graphql(document, new HashMap<String, Object>(variables), null);
    }

    GraphQlResponse admin(String document) {
        return admin(document, Map.of());
    }

    GraphQlResponse admin(String document, Map<String, Object> variables) {
        return graphql(document, variables, token(admin));
    }

    /** An admin call that must succeed. */
    GraphQlResponse adminOk(String document, Map<String, Object> variables) {
        GraphQlResponse response = admin(document, variables);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return response;
    }

    GraphQlResponse as(TestUser user, String document, Map<String, Object> variables) {
        return graphql(document, variables, token(user));
    }

    /** The field names and rules of a VALIDATION_FAILED answer, as {@code field/rule}. */
    static List<String> violations(GraphQlResponse response) {
        assertThat(response.errorCode()).as(response.body()).isEqualTo("VALIDATION_FAILED");
        List<Map<String, String>> fields = response.path("$.errors[0].extensions.fields");
        return fields.stream().map(f -> f.get("field") + "/" + f.get("rule")).toList();
    }

    // ---- fixtures ---------------------------------------------------------------------------------

    UUID place(String name, double lat, double lng) {
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code, latitude,
                                   longitude, admin_area, province_code, country_code, last_synced_at, created_at)
                VALUES (?, 'GOOGLE', ?, ?, ?, ?, 'OTHER', ?, ?, 'Istanbul', '34', 'TR', ?, ?)""",
                id, "ref-" + id, name, TextFolding.fold(name), TextFolding.fold(name), lat, lng, now, now);
        return id;
    }

    UUID place() {
        return place("Place " + UUID.randomUUID(), ISTANBUL_LAT, ISTANBUL_LNG);
    }

    /** A check-in of the user at the place, made at the place itself through the real operation. */
    GraphQlResponse checkIn(TestUser user, UUID placeId) {
        double[] at = jdbc.queryForObject("SELECT latitude, longitude FROM place WHERE id = ?",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2)}, placeId);
        Map<String, Object> position = new HashMap<>();
        position.put("latitude", at[0]);
        position.put("longitude", at[1]);
        position.put("accuracyMeters", 10.0);
        position.put("isMocked", false);
        Map<String, Object> input = new HashMap<>();
        input.put("clientRequestId", UUID.randomUUID().toString());
        input.put("placeId", placeId.toString());
        input.put("position", position);
        input.put("mediaIds", List.of());
        return as(user, """
                mutation($input: CreateCheckInInput!) { createCheckIn(input: $input) {
                    checkIn { id } scoringEligible points { total } newBadges { id code } completedChallenges { id }
                    challengeProgress { id current target } } }""", Map.of("input", input));
    }

    UUID checkInOk(TestUser user, UUID placeId) {
        GraphQlResponse response = checkIn(user, placeId);
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        return UUID.fromString(response.path("$.data.createCheckIn.checkIn.id"));
    }

    int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    int audit(String action) {
        return count("SELECT count(*) FROM admin_audit_log WHERE action = ?", action);
    }

    long points(TestUser user) {
        Long value = jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class, user.id());
        return value == null ? 0 : value;
    }

    /** A user who registered and verified through the real operations, so that the password works. */
    record Real(TestUser user, String refreshToken, String username) {}

    static final String PASSWORD = "Passw0rd!x";

    Real real(String username) {
        String email = username + "@example.com";
        Map<String, Object> register = new HashMap<>();
        register.put("firstName", "Real");
        register.put("lastName", "Person");
        register.put("username", username);
        register.put("email", email);
        register.put("password", PASSWORD);
        register.put("passwordConfirmation", PASSWORD);
        assertThat(graphql("mutation($i: RegisterInput!) { register(input: $i) { email } }", Map.of("i", register)).value("$.errors"))
                .isNull();
        List<MailMessage> mails = mailbox.sent().stream().filter(m -> m.to().equals(email)).toList();
        Matcher matcher = SIX_DIGITS.matcher(mails.get(mails.size() - 1).text());
        assertThat(matcher.find()).isTrue();
        GraphQlResponse verified = graphql("""
                mutation($i: VerifyEmailInput!) { verifyEmail(input: $i) { accessToken refreshToken account { id } } }""",
                Map.of("i", Map.of("email", email, "code", matcher.group(), "device", Map.of("platform", "IOS"))));
        assertThat(verified.value("$.errors")).as(verified.body()).isNull();
        UUID id = UUID.fromString(verified.path("$.data.verifyEmail.account.id"));
        UUID family = jdbc.queryForObject("SELECT family_id FROM user_session WHERE user_id = ? LIMIT 1", UUID.class, id);
        return new Real(new TestUser(id, family, verified.path("$.data.verifyEmail.accessToken")),
                verified.path("$.data.verifyEmail.refreshToken"), username);
    }

    // ---- a document for any root field, built from the schema ---------------------------------------

    /** {@code query { field(args) { __typename } }} with harmless literals for the required arguments. */
    static String documentOf(String kind, GraphQLFieldDefinition field) {
        StringBuilder text = new StringBuilder(kind).append(" { ").append(field.getName());
        List<String> arguments = new ArrayList<>();
        field.getArguments().forEach(argument -> {
            if (GraphQLTypeUtil.isNonNull(argument.getType()) && !argument.hasSetDefaultValue()) {
                arguments.add(argument.getName() + ": " + literal(argument.getType()));
            }
        });
        if (!arguments.isEmpty()) {
            text.append('(').append(String.join(", ", arguments)).append(')');
        }
        GraphQLType returned = GraphQLTypeUtil.unwrapAll(field.getType());
        if (returned instanceof GraphQLObjectType) {
            text.append(" { __typename }");
        }
        return text.append(" }").toString();
    }

    /** A literal of the type with harmless values: the first enum value, one, a text, a nil-like UUID. */
    private static String literal(GraphQLInputType type) {
        if (type instanceof GraphQLNonNull nonNull) {
            return literal((GraphQLInputType) nonNull.getWrappedType());
        }
        if (type instanceof GraphQLList list) {
            return "[" + literal((GraphQLInputType) list.getWrappedType()) + "]";
        }
        if (type instanceof GraphQLEnumType enumType) {
            return enumType.getValues().get(0).getName();
        }
        if (type instanceof GraphQLInputObjectType object) {
            List<String> fields = new ArrayList<>();
            for (GraphQLInputObjectField field : object.getFieldDefinitions()) {
                if (GraphQLTypeUtil.isNonNull(field.getType()) && !field.hasSetDefaultValue()) {
                    fields.add(field.getName() + ": " + literal(field.getType()));
                }
            }
            return "{" + String.join(", ", fields) + "}";
        }
        if (type instanceof GraphQLScalarType scalar) {
            return switch (scalar.getName()) {
                case "Int" -> "1";
                case "Float" -> "1.0";
                case "Boolean" -> "true";
                case "ID" -> "\"" + new UUID(0, 1) + "\"";
                case "DateTime" -> "\"2026-01-01T00:00:00Z\"";
                default -> "\"x\"";
            };
        }
        throw new IllegalStateException("No literal for " + type);
    }
}
