package com.marlowefinch.ops;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Shared, hand-written checks for the query parameters of the /api endpoints (TODO-232). */
final class QueryValidator {

    static final int MAX_SPAN_DAYS = 366;
    static final int MIN_LIMIT = 1;
    static final int MAX_LIMIT = 500;

    private QueryValidator() {
    }

    /** Validates the dates only; throws {@link InvalidRequestException} on any problem. */
    static DateRange dateRange(String from, String to, Clock clock) {
        List<String> errors = new ArrayList<>();
        DateRange range = dateRange(from, to, clock, errors);
        throwIfAny(errors);
        return range;
    }

    /** Validates dates and limit together so every problem is reported at once. */
    static LateQuery lateQuery(String from, String to, String limit, int defaultLimit, Clock clock) {
        List<String> errors = new ArrayList<>();
        DateRange range = dateRange(from, to, clock, errors);
        int parsedLimit = limit(limit, defaultLimit, errors);
        throwIfAny(errors);
        return new LateQuery(range, parsedLimit);
    }

    record LateQuery(DateRange range, int limit) {
    }

    private static DateRange dateRange(String from, String to, Clock clock, List<String> errors) {
        LocalDate today = LocalDate.now(clock);
        boolean fromOk = true;
        boolean toOk = true;
        LocalDate end = null;
        LocalDate start = null;

        if (isMissing(to)) {
            end = today;
        } else {
            end = parseDate(to);
            if (end == null) {
                toOk = false;
                errors.add("to must be an ISO date (YYYY-MM-DD)");
            }
        }
        if (isMissing(from)) {
            // Default start is 30 days before the effective end, so the default is always ordered.
            start = (end != null ? end : today).minusDays(DateRange.DEFAULT_DAYS);
        } else {
            start = parseDate(from);
            if (start == null) {
                fromOk = false;
                errors.add("from must be an ISO date (YYYY-MM-DD)");
            }
        }

        if (fromOk && toOk) {
            if (start.isAfter(end)) {
                errors.add("from must be on or before to");
            } else if (ChronoUnit.DAYS.between(start, end) > MAX_SPAN_DAYS) {
                errors.add("the range must span at most 366 days");
            }
            return new DateRange(start, end);
        }
        return null;
    }

    private static int limit(String raw, int defaultLimit, List<String> errors) {
        if (isMissing(raw)) {
            return defaultLimit;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value >= MIN_LIMIT && value <= MAX_LIMIT) {
                return value;
            }
        } catch (NumberFormatException e) {
            // falls through to the error below
        }
        errors.add("limit must be an integer between 1 and 500");
        return defaultLimit;
    }

    private static LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static boolean isMissing(String value) {
        return value == null || value.isBlank();
    }

    private static void throwIfAny(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }
    }
}
