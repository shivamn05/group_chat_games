package group_chat_games;

import java.time.*;

/** All game dates are derived here so the rest of the bot uses one timezone rule. */
public final class BusinessTime {
    public static final ZoneId ZONE = ZoneId.of("Asia/Singapore");

    private BusinessTime() {}

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static LocalDate weekStart(LocalDate date) {
        return date.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static LocalDate currentWeekStart() {
        return weekStart(today());
    }

    public static Instant nowUtc() {
        return Instant.now();
    }

    public static ZonedDateTime nextAnnouncement() {
        LocalDate date = today();
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY && java.time.LocalTime.now(ZONE).isBefore(java.time.LocalTime.of(22, 0))) {
            return ZonedDateTime.of(date, java.time.LocalTime.of(22, 0), ZONE);
        }
        long daysUntilSunday = (DayOfWeek.SUNDAY.getValue() - date.getDayOfWeek().getValue() + 7) % 7;
        if (daysUntilSunday == 0) daysUntilSunday = 7;
        return ZonedDateTime.of(date.plusDays(daysUntilSunday),
                java.time.LocalTime.of(22, 0), ZONE);
    }
}
