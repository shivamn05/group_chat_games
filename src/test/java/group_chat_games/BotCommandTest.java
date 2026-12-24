package group_chat_games;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BotCommandTest {
    @Test
    void recognizesCommandWithArguments() {
        assertEquals(BotCommand.START, BotCommand.from("/start username"));
    }

    @Test
    void recognizesKnownCommandsCaseInsensitively() {
        assertEquals(BotCommand.WEEKLY, BotCommand.from("/WEEKLY"));
    }

    @Test
    void ignoresUnknownText() {
        assertNull(BotCommand.from("hello there"));
    }

    @Test
    void removesTelegramBotAddressFromCommand() {
        assertEquals("/games", GameBot.normalizeCommand("/games@GroupChatGameBot"));
        assertEquals("/start username", GameBot.normalizeCommand("/start@GroupChatGameBot username"));
    }
}
