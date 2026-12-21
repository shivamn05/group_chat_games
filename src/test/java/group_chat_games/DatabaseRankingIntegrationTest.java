package group_chat_games;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.ResultSet;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseRankingIntegrationTest {
    private final long runId = Math.abs(System.nanoTime() % 1_000_000);
    private final long chatId = -987000000L - runId;
    private final long secondChatId = -988000000L - runId;
    private final long userId = 987000000L + runId;
    private final long secondUserId = 988000000L + runId;

    @BeforeEach
    void setUp() { Database.deleteChatDatabase(chatId); Database.deleteChatDatabase(secondChatId); }

    @AfterEach
    void tearDown() { Database.deleteChatDatabase(chatId); Database.deleteChatDatabase(secondChatId); }

    @Test
    void rejectsDuplicateSubmissionInTheSameGroup() throws Exception {
        Database.createPlayer(chatId, userId, "Test Player " + runId, null, "group");
        GameSubmission submission = submission("wordle", 3, true);
        Database.saveSubmission(chatId, userId, submission);
        assertThrows(IllegalArgumentException.class, () -> Database.saveSubmission(chatId, userId, submission));
    }

    @Test
    void backfillsCentralSubmissionWhenPlayerJoinsAnotherGroup() throws Exception {
        Database.createPlayer(chatId, userId, "Backfill Player " + runId, null, "group");
        GameSubmission submission = submission("krillion", 250, true);
        Database.saveGlobalSubmission(userId, submission);
        Database.saveSubmission(chatId, userId, submission);

        Database.createPlayer(secondChatId, userId, "Backfill Player " + runId, null, "group");
        assertEquals(1, count(secondChatId, "SELECT COUNT(*) FROM daily_submissions WHERE player_id=(SELECT id FROM players WHERE telegram_user_id=?)" , userId));
    }

    @Test
    void groupDatabasesKeepPlayersSeparate() throws Exception {
        Database.createPlayer(chatId, userId, "Player A " + runId, null, "group");
        Database.createPlayer(secondChatId, secondUserId, "Player B " + runId, null, "group");
        assertEquals(1, count(chatId, "SELECT COUNT(*) FROM players", new Object[0]));
        assertEquals(1, count(secondChatId, "SELECT COUNT(*) FROM players", new Object[0]));
    }

    @Test
    void inactiveGameDoesNotContributeWeeklyPoints() throws Exception {
        Database.createPlayer(chatId, userId, "Weekly Player " + runId, null, "group");
        Database.setGameActive(chatId, "krillion", false);
        Database.saveSubmission(chatId, userId, submission("krillion", 700, true));
        RankingService.calculateWeekly(chatId, BusinessTime.currentWeekStart());
        assertEquals(0, count(chatId, "SELECT total_points FROM weekly_rankings WHERE player_id=(SELECT id FROM players WHERE telegram_user_id=?)", userId));
    }

    @Test
    void weeklyKrillionRankingAwardsFivePointsToFirstPlace() throws Exception {
        Database.createPlayer(chatId, userId, "First Player " + runId, null, "group");
        Database.createPlayer(chatId, secondUserId, "Second Player " + runId, null, "group");
        Database.saveSubmission(chatId, userId, submission("krillion", 400, true));
        Database.saveSubmission(chatId, secondUserId, submission("krillion", 200, true));
        RankingService.calculateWeekly(chatId, BusinessTime.currentWeekStart());
        assertEquals(5, count(chatId, "SELECT points FROM weekly_game_points WHERE player_id=(SELECT id FROM players WHERE telegram_user_id=?) AND game='krillion'", userId));
    }

    private GameSubmission submission(String game, int score, boolean win) {
        return new GameSubmission(game, 1, BusinessTime.puzzleDate(game), score, null, null, null, win, game + " test");
    }

    private int count(long chat, String sql, Object... args) throws Exception {
        try (var c = Database.connect(chat); var p = c.prepareStatement(sql)) {
            for (int i=0; i<args.length; i++) p.setObject(i + 1, args[i]);
            try (ResultSet r = p.executeQuery()) { return r.next() ? r.getInt(1) : 0; }
        }
    }
}
