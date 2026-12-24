package group_chat_games;

import java.time.*;

/** All game dates are derived here so the rest of the bot uses one timezone rule. */
public final class BusinessTime {
    public static final ZoneId ZONE = ZoneId.of("Asia/Singapore");

    private BusinessTime() {}

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    /**
     * Puzzle date for a game. Wordle and Connections reset at midnight;
     * Krillion and Chainle reset at 13:00 Singapore time.
     */
    public static LocalDate puzzleDate(String game) {
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        if (("krillion".equals(game) || "chainle".equals(game))
                && now.toLocalTime().isBefore(java.time.LocalTime.of(13, 0))) {
            return now.toLocalDate().minusDays(1);
        }
        return now.toLocalDate();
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
        long daysUntilMonday = (DayOfWeek.MONDAY.getValue() - date.getDayOfWeek().getValue() + 7) % 7;
        ZonedDateTime target = ZonedDateTime.of(date.plusDays(daysUntilMonday),
                java.time.LocalTime.of(13, 0), ZONE);
        return target.isAfter(ZonedDateTime.now(ZONE)) ? target : target.plusWeeks(1);
    }
}
