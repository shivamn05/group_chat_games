package group_chat_games;

/** Commands understood by the bot after Telegram's optional @bot suffix is removed. */
public enum BotCommand {
    START("/start"),
    SUBMIT("/submit"),
    WORDLE("/wordle"),
    CONNECTIONS("/connections"),
    KRILLION("/krillion"),
    CHAINLE("/chainle"),
    HELP("/help"),
    GAMES("/games"),
    SET_NAME("/setname"),
    CHANGE_ID("/changeid"),
    ME("/me"),
    TODAY("/today"),
    DAILY("/daily"),
    WEEKLY("/weekly"),
    STATISTICS("/statistics"),
    CANCEL("/cancel");

    private final String text;

    BotCommand(String text) { this.text = text; }

    public static BotCommand from(String text) {
        if (text == null) return null;
        String command = text.trim().split("\\s+", 2)[0].toLowerCase();
        for (BotCommand value : values()) if (value.text.equals(command)) return value;
        return null;
    }
}
