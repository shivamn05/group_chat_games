package group_chat_games;

/** Shared user-facing messages used by command handlers. */
public final class BotMessages {
    private BotMessages() {}

    public static final String CHOOSE_USERNAME = "Welcome! Please choose your leaderboard username.";
    public static final String ENTER_USERNAME = "Enter your new leaderboard username.";
    public static final String ENTER_DISPLAY_NAME = "Reply to this message with your new display name (or use /cancel).";
    public static final String CANCELLED = "Cancelled.";
    public static final String SUBMISSION_CANCELLED = "Submission cancelled.";
    public static final String CHOOSE_MENU_OPTION = "Please choose an option from the menu.";
    public static final String CHOOSE_USERNAME_FIRST = "Please choose your leaderboard username first.";
    public static final String CHANGE_ID_GROUP_ONLY = "Use /changeID in the group where you want to change your leaderboard name.";
    public static final String ADMIN_ONLY_GAMES = "Only group administrators can change the active games.";
    public static final String GAMES_SAVED = "✅ Active games saved for this group.";
    public static final String NO_PENDING_SUBMISSION = "There is no pending submission to confirm.";

    public static String submissionPrompt(String game) {
        return game == null
                ? "Paste your copied Wordle, Connections, Krillion, or Chainle result here."
                : "Paste your copied " + game + " result here.";
    }

    public static String wrongGame(String game) {
        return "Wrong game. Please paste a " + game + " result, or choose the correct game button.";
    }

    public static String savedSubmission(String game, int groups) {
        return "Saved your " + game + " result to " + groups + " group ranking(s).";
    }

    public static String unregisteredSubmission() {
        return "Your result was read, but you are not registered in any group. Send /start in each group where you want to participate.";
    }

    public static String confirmation(GameSubmission submission, String result) {
        return "I found:\n\nGame: " + submission.game() + "\nPuzzle: #" + submission.puzzleNumber()
                + "\nResult: " + result + "\nDate: " + submission.puzzleDate() + "\n\nSave this result?";
    }
}
