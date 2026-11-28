package com.gezgin.common.graphql;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/**
 * The {@code DateTime} scalar (D-025): an ISO-8601 instant. Output is always UTC with exactly three
 * fractional digits and a {@code Z} suffix; input must be a string with a {@code Z} suffix.
 */
@Configuration(proxyBeanMethods = false)
public class DateTimeScalar {

    private static final DateTimeFormatter OUTPUT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private static final Pattern INPUT =
            Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,9})?Z");

    /** The scalar type, usable directly in unit tests. */
    public static final GraphQLScalarType TYPE = GraphQLScalarType.newScalar()
            .name("DateTime")
            .description("An instant in time: ISO-8601 in UTC with a Z suffix.")
            .coercing(new DateTimeCoercing())
            .build();

    @Bean
    RuntimeWiringConfigurer dateTimeScalarConfigurer() {
        return wiring -> wiring.scalar(TYPE);
    }

    static final class DateTimeCoercing implements Coercing<Instant, String> {

        @Override
        public String serialize(Object input, GraphQLContext context, Locale locale) {
            Instant instant = switch (input) {
                case Instant i -> i;
                case OffsetDateTime o -> o.toInstant();
                case ZonedDateTime z -> z.toInstant();
                case null, default -> throw new CoercingSerializeException(
                        "Expected an Instant, OffsetDateTime or ZonedDateTime but was "
                                + (input == null ? "null" : input.getClass().getSimpleName()));
            };
            return OUTPUT.format(instant.truncatedTo(ChronoUnit.MILLIS));
        }

        @Override
        public Instant parseValue(Object input, GraphQLContext context, Locale locale) {
            if (input instanceof String text) {
                try {
                    return parse(text);
                } catch (DateTimeParseException e) {
                    throw new CoercingParseValueException(invalidMessage(), e);
                }
            }
            throw new CoercingParseValueException("Expected a string for DateTime");
        }

        @Override
        public Instant parseLiteral(
                Value<?> input, CoercedVariables variables, GraphQLContext context, Locale locale) {
            if (input instanceof StringValue text) {
                try {
                    return parse(text.getValue());
                } catch (DateTimeParseException e) {
                    throw new CoercingParseLiteralException(invalidMessage(), e);
                }
            }
            throw new CoercingParseLiteralException("Expected a string literal for DateTime");
        }

        @Override
        public Value<?> valueToLiteral(Object input, GraphQLContext context, Locale locale) {
            return StringValue.newStringValue(serialize(input, context, locale)).build();
        }

        private static Instant parse(String text) {
            if (!INPUT.matcher(text).matches()) {
                throw new DateTimeParseException("Not an ISO-8601 UTC instant", text, 0);
            }
            return Instant.parse(text);
        }

        private static String invalidMessage() {
            return "Invalid DateTime: expected an ISO-8601 instant in UTC ending in Z, "
                    + "for example 2026-01-15T10:00:00.000Z";
        }
    }
}
