package com.marlowefinch.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Plain unit tests (no Spring) for the TODO-232 query checks. */
class QueryValidatorTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-21T12:00:00Z"), ZoneOffset.UTC);

    private static List<String> errorsOf(Runnable call) {
        try {
            call.run();
        } catch (InvalidRequestException e) {
            return e.getErrors();
        }
        throw new AssertionError("expected InvalidRequestException");
    }

    @Test
    void aSpanOf366DaysPasses() {
        DateRange range = QueryValidator.dateRange("2025-09-20", "2026-09-21", CLOCK);
        assertThat(range.from()).isEqualTo(LocalDate.parse("2025-09-20"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-09-21"));
    }

    @Test
    void aSpanOf367DaysFails() {
        assertThat(errorsOf(() -> QueryValidator.dateRange("2025-09-19", "2026-09-21", CLOCK)))
                .containsExactly("the range must span at most 366 days");
    }

    @Test
    void fromEqualToToPasses() {
        DateRange range = QueryValidator.dateRange("2026-09-01", "2026-09-01", CLOCK);
        assertThat(range.from()).isEqualTo(range.to());
    }

    @Test
    void fromAfterToFails() {
        assertThat(errorsOf(() -> QueryValidator.dateRange("2026-09-21", "2026-09-01", CLOCK)))
                .containsExactly("from must be on or before to");
    }

    @Test
    void noParametersDefaultToTheLast30DaysEndingToday() {
        DateRange range = QueryValidator.dateRange(null, null, CLOCK);
        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-08-22"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-09-21"));
    }

    @Test
    void onlyToGivenDefaultsFromToThirtyDaysBeforeTo() {
        DateRange range = QueryValidator.dateRange(null, "2026-03-31", CLOCK);
        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-03-01"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-03-31"));
    }

    @Test
    void onlyFromGivenDefaultsToToToday() {
        DateRange range = QueryValidator.dateRange("2026-09-01", null, CLOCK);
        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-09-01"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-09-21"));
    }

    @Test
    void blankValuesMeanDefault() {
        DateRange range = QueryValidator.dateRange("", "   ", CLOCK);
        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-08-22"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-09-21"));
    }

    @Test
    void malformedDatesGiveOneErrorEachAndSkipTheOrderCheck() {
        assertThat(errorsOf(() -> QueryValidator.dateRange("bad", "worse", CLOCK)))
                .containsExactly("to must be an ISO date (YYYY-MM-DD)", "from must be an ISO date (YYYY-MM-DD)");
    }

    @Test
    void dateRangeResolveDelegatesToTheValidator() {
        assertThat(errorsOf(() -> DateRange.resolve("next-tuesday", null, CLOCK)))
                .containsExactly("from must be an ISO date (YYYY-MM-DD)");
    }

    @Test
    void limitDefaultsWhenMissingOrBlank() {
        assertThat(QueryValidator.lateQuery(null, null, null, 20, CLOCK).limit()).isEqualTo(20);
        assertThat(QueryValidator.lateQuery(null, null, " ", 20, CLOCK).limit()).isEqualTo(20);
    }

    @Test
    void limitBoundariesOneAndFiveHundredPass() {
        assertThat(QueryValidator.lateQuery(null, null, "1", 20, CLOCK).limit()).isEqualTo(1);
        assertThat(QueryValidator.lateQuery(null, null, "500", 20, CLOCK).limit()).isEqualTo(500);
    }

    @Test
    void limitOutsideTheRangeOrNotAnIntegerFails() {
        for (String bad : new String[] {"0", "-1", "501", "abc", "1.5", "99999999999"}) {
            assertThat(errorsOf(() -> QueryValidator.lateQuery(null, null, bad, 20, CLOCK)))
                    .containsExactly("limit must be an integer between 1 and 500");
        }
    }

    @Test
    void lateQueryCollectsDateAndLimitErrorsTogether() {
        assertThat(errorsOf(() -> QueryValidator.lateQuery("bad", "bad", "0", 20, CLOCK)))
                .containsExactly(
                        "to must be an ISO date (YYYY-MM-DD)",
                        "from must be an ISO date (YYYY-MM-DD)",
                        "limit must be an integer between 1 and 500");
    }
}
