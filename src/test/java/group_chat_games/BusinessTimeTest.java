package group_chat_games;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BusinessTimeTest {
    @Test
    void weekStartsOnMonday() {
        assertEquals(DayOfWeek.MONDAY, BusinessTime.weekStart(LocalDate.of(2026, 12, 20)).getDayOfWeek());
        assertEquals(LocalDate.of(2026, 12, 14), BusinessTime.weekStart(LocalDate.of(2026, 12, 20)));
    }

    @Test
    void businessTimezoneIsSingapore() {
        assertEquals("Asia/Singapore", BusinessTime.ZONE.getId());
    }
}
