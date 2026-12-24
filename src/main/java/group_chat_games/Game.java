package group_chat_games;

import java.util.List;

/** Games supported by the bot and their stable database codes. */
public enum Game {
    WORDLE("wordle", "🟩 Wordle"),
    CONNECTIONS("connections", "🟪 Connections"),
    KRILLION("krillion", "🦐 Krillion"),
    CHAINLE("chainle", "🔗 Chainle");

    private final String code;
    private final String title;

    Game(String code, String title) {
        this.code = code;
        this.title = title;
    }

    public String code() { return code; }
    public String title() { return title; }

    public static boolean isKnown(String code) {
        for (Game game : values()) if (game.code.equals(code)) return true;
        return false;
    }

    public static List<String> codes() {
        return List.of(WORDLE.code, CONNECTIONS.code, KRILLION.code, CHAINLE.code);
    }

    public static Game fromCode(String code) {
        for (Game game : values()) if (game.code.equals(code)) return game;
        throw new IllegalArgumentException("Unknown game: " + code);
    }
}
