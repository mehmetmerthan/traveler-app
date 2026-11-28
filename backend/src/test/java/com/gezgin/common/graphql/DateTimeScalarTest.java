package com.gezgin.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import java.math.BigInteger;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DateTimeScalarTest {

    private final Coercing<Instant, String> coercing = new DateTimeScalar.DateTimeCoercing();
    private final GraphQLContext context = GraphQLContext.getDefault();

    @Test
    void serializesInstantAsUtcWithMillisecondsAndZ() {
        Instant instant = Instant.parse("2026-01-15T10:00:00Z");
        assertThat(coercing.serialize(instant, context, Locale.ROOT)).isEqualTo("2026-01-15T10:00:00.000Z");
    }

    @Test
    void serializationTruncatesToMilliseconds() {
        Instant instant = Instant.parse("2026-01-15T10:00:00.123456789Z");
        assertThat(coercing.serialize(instant, context, Locale.ROOT)).isEqualTo("2026-01-15T10:00:00.123Z");
    }

    @Test
    void serializesOffsetAndZonedDateTimesInUtc() {
        OffsetDateTime offset = OffsetDateTime.parse("2026-01-15T13:00:00+03:00");
        ZonedDateTime zoned = ZonedDateTime.of(2026, 1, 15, 13, 0, 0, 0, ZoneId.of("Europe/Istanbul"));
        assertThat(coercing.serialize(offset, context, Locale.ROOT)).isEqualTo("2026-01-15T10:00:00.000Z");
        assertThat(coercing.serialize(zoned, context, Locale.ROOT)).isEqualTo("2026-01-15T10:00:00.000Z");
    }

    @Test
    void serializeRejectsOtherTypes() {
        assertThatThrownBy(() -> coercing.serialize("2026-01-15T10:00:00Z", context, Locale.ROOT))
                .isInstanceOf(CoercingSerializeException.class);
        assertThatThrownBy(() -> coercing.serialize(null, context, Locale.ROOT))
                .isInstanceOf(CoercingSerializeException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-01-15T10:00:00Z", "2026-01-15T10:00:00.5Z", "2026-01-15T10:00:00.123456789Z"})
    void parseValueAcceptsUtcInstants(String text) {
        assertThat(coercing.parseValue(text, context, Locale.ROOT)).isEqualTo(Instant.parse(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "not a date", "2026-01-15", "2026-01-15T10:00:00", "2026-01-15T10:00:00+03:00",
            "2026-01-15T10:00:00+00:00", "2026-01-15 10:00:00Z", "2026-13-15T10:00:00Z", "2026-02-30T10:00:00Z",
            "2026-01-15T25:00:00Z", "2026-01-15t10:00:00z", " 2026-01-15T10:00:00Z", "2026-01-15T10:00:00Z "})
    void parseValueRejectsInvalidInput(String text) {
        assertThatThrownBy(() -> coercing.parseValue(text, context, Locale.ROOT))
                .isInstanceOf(CoercingParseValueException.class);
    }

    @Test
    void parseValueRejectsNonStrings() {
        assertThatThrownBy(() -> coercing.parseValue(1_768_471_200_000L, context, Locale.ROOT))
                .isInstanceOf(CoercingParseValueException.class);
        assertThatThrownBy(() -> coercing.parseValue(null, context, Locale.ROOT))
                .isInstanceOf(CoercingParseValueException.class);
    }

    @Test
    void parseLiteralAcceptsUtcStringLiteral() {
        Instant parsed = coercing.parseLiteral(
                new StringValue("2026-01-15T10:00:00.250Z"), CoercedVariables.emptyVariables(), context, Locale.ROOT);
        assertThat(parsed).isEqualTo(Instant.parse("2026-01-15T10:00:00.250Z"));
    }

    @Test
    void parseLiteralRejectsInvalidStringsAndOtherLiterals() {
        assertThatThrownBy(() -> coercing.parseLiteral(
                new StringValue("2026-01-15T10:00:00+03:00"), CoercedVariables.emptyVariables(), context, Locale.ROOT))
                .isInstanceOf(CoercingParseLiteralException.class);
        assertThatThrownBy(() -> coercing.parseLiteral(
                new IntValue(BigInteger.ONE), CoercedVariables.emptyVariables(), context, Locale.ROOT))
                .isInstanceOf(CoercingParseLiteralException.class);
    }

    @Test
    void valueToLiteralProducesTheSerializedString() {
        var literal = coercing.valueToLiteral(Instant.parse("2026-01-15T10:00:00Z"), context, Locale.ROOT);
        assertThat(literal).isInstanceOfSatisfying(StringValue.class,
                value -> assertThat(value.getValue()).isEqualTo("2026-01-15T10:00:00.000Z"));
    }
}
