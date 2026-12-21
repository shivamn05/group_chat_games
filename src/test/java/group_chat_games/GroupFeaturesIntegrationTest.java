package group_chat_games;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class GroupFeaturesIntegrationTest {
    private final long chatId = -989000000L - Math.abs(System.nanoTime() % 1_000_000);
    private final long userId = 989000000L + Math.abs(System.nanoTime() % 1_000_000);

    @AfterEach
    void cleanup() { Database.deleteChatDatabase(chatId); }

    @Test
    void announcementCanOnlyBeClaimedOncePerWeek() {
        LocalDate week = BusinessTime.currentWeekStart();
        assertTrue(Database.claimWeeklyAnnouncement(chatId, week));
        assertFalse(Database.claimWeeklyAnnouncement(chatId, week));
    }

    @Test
    void statisticsIncludesOnlyActiveGames() {
        Database.createPlayer(chatId, userId, "Stats Player " + userId, null, "group");
        Database.setGameActive(chatId, "chainle", false);
        String statistics = RankingService.statistics(chatId);
        assertTrue(statistics.contains("Wordle"));
        assertTrue(statistics.contains("Krillion"));
        assertFalse(statistics.contains("Chainle"));
    }

    @Test
    void removedGroupDatabaseIsDeleted() throws Exception {
        Database.initialize(chatId);
        Path database = Path.of("databases", "chat_" + chatId + ".db");
        assertTrue(Files.exists(database));
        Database.deleteChatDatabase(chatId);
        assertFalse(Files.exists(database));
    }
}
