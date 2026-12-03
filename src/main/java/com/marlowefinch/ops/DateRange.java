package com.marlowefinch.ops;

import java.time.Clock;
import java.time.LocalDate;

/**
 * A closed date range for the query endpoints.
 *
 * Both bounds default to "the last 30 days ending today". {@link #resolve} validates the
 * raw request strings (see {@link QueryValidator}); the record constructor itself accepts
 * any values so repositories and tests can build arbitrary ranges.
 */
public record DateRange(LocalDate from, LocalDate to) {

    public static final int DEFAULT_DAYS = 30;

    /** @throws InvalidRequestException when a date is malformed, out of order or spans too long */
    public static DateRange resolve(String from, String to, Clock clock) {
        return QueryValidator.dateRange(from, to, clock);
    }
}
