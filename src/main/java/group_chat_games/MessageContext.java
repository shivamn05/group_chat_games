package group_chat_games;

/** Immutable context shared by message handlers for one Telegram message. */
public record MessageContext(
        long chatId,
        long userId,
        String text,
        String rawText,
        String conversationKey,
        String telegramUsername,
        String chatType,
        boolean groupChat) {
}
