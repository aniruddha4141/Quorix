package com.quorix.passwordmanager.utilities;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Formats timestamps into consistent, concise human-readable desktop strings.
 */
public final class DateFormatter {

    private static final DateTimeFormatter SHORT_DATE =
            DateTimeFormatter.ofPattern("MMM dd, yyyy").withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm").withZone(ZoneId.systemDefault());

    private DateFormatter() {
    }

    public static String formatDate(Instant instant) {
        if (instant == null) {
            return "—";
        }
        return SHORT_DATE.format(instant);
    }

    public static String formatDateTime(Instant instant) {
        if (instant == null) {
            return "—";
        }
        return DATE_TIME.format(instant);
    }

    public static String formatRelative(Instant instant) {
        if (instant == null) {
            return "Never";
        }
        Duration diff = Duration.between(instant, Instant.now());
        long minutes = Math.max(0, diff.toMinutes());
        if (minutes < 1) {
            return "Just now";
        }
        if (minutes < 60) {
            return minutes + "m ago";
        }
        long hours = diff.toHours();
        if (hours < 24) {
            return hours + "h ago";
        }
        long days = diff.toDays();
        if (days == 1) {
            return "Yesterday";
        }
        if (days < 7) {
            return days + "d ago";
        }
        return SHORT_DATE.format(instant);
    }
}
