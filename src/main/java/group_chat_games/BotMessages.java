package group_chat_games;

/** Shared user-facing messages used by command handlers. */
public final class BotMessages {
    private BotMessages() {}

    public static final String CHOOSE_USERNAME = "Welcome! Please choose your leaderboard username.";
    public static final String ENTER_USERNAME = "Enter your new leaderboard username.";
    public static final String ENTER_DISPLAY_NAME = "Please enter a display name (or use /cancel).";
    public static final String CANCELLED = "Cancelled.";
    public static final String SUBMISSION_CANCELLED = "Submission cancelled.";
    public static final String CHOOSE_MENU_OPTION = "Please choose an option from the menu.";
    public static final String CHOOSE_USERNAME_FIRST = "Please choose your leaderboard username first.";

    public static String submissionPrompt(String game) {
        return game == null
                ? "Paste your copied Wordle, Connections, Krillion, or Chainle result here."
                : "Paste your copied " + game + " result here.";
    }

    public static String wrongGame(String game) {
        return "Wrong game. Please paste a " + game + " result, or choose the correct game button.";
    }
}
