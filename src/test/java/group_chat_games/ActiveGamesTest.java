package group_chat_games;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ActiveGamesTest {
    private final long chatId = -987654321L;

    @AfterEach
    void cleanup() { Database.deleteChatDatabase(chatId); }

    @Test
    void allGamesAreActiveByDefault() {
        assertEquals(4, Database.activeGames(chatId).values().stream().filter(Boolean::booleanValue).count());
    }

    @Test
    void atLeastOneGameMustRemainActive() {
        Database.setGameActive(chatId, "wordle", false);
        Database.setGameActive(chatId, "connections", false);
        Database.setGameActive(chatId, "krillion", false);
        assertThrows(IllegalArgumentException.class, () -> Database.setGameActive(chatId, "chainle", false));
        assertTrue(Database.activeGames(chatId).get("chainle"));
    }

    @Test
    void unknownGameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Database.setGameActive(chatId, "unknown", false));
    }
}
