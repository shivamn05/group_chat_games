package group_chat_games;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RankingServiceExtractionTest {
    private final long chatId = -990000000L - Math.abs(System.nanoTime() % 1_000_000);
    private final long userId = 990000000L + Math.abs(System.nanoTime() % 1_000_000);

    @AfterEach
    void cleanup() { Database.deleteChatDatabase(chatId); }

    @Test
    void gameOwnsOrderingAndWordleScoring() {
        assertTrue(Game.WORDLE.dailyOrder().contains("guesses ASC"));
        assertTrue(Game.CONNECTIONS.dailyOrder().contains("categories_solved DESC"));
        assertTrue(Game.WORDLE.wordlePoints(1) > Game.WORDLE.wordlePoints(4));
        assertTrue(Game.WORDLE.resultText(true, 3, null, null, null).contains("guesses"));
    }

    @Test
    void dailyServiceReportsEmptyGames() {
        String result = DailyRankingService.today(chatId);
        assertTrue(result.contains("Today's Leaderboards"));
        assertTrue(result.contains("No submissions yet."));
    }

    @Test
    void weeklyServiceReportsNoActiveMembers() {
        Database.createPlayer(chatId, userId, "Weekly Test Player " + userId, null, "group");
        assertTrue(WeeklyRankingService.current(chatId).contains("No active members this week"));
    }
}
