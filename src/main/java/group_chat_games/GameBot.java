package group_chat_games;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

public class GameBot extends TelegramLongPollingBot {
    private final String token;
    private final Map<String, Boolean> awaitingName = new ConcurrentHashMap<>();
    private final Map<Long, Long> lastRequest = new ConcurrentHashMap<>();

    public GameBot(String token) { this.token = token; }

    @Override
    public String getBotUsername() {
      return "GroupChatGameBot";
    }

    @Override
    public String getBotToken() {
        return token;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) return;
        var msg = update.getMessage();
        var user = msg.getFrom();
        long chatId = msg.getChatId();
        long id = user.getId();
        String text = msg.getText().trim();
        long now = System.currentTimeMillis();
        Long previous = lastRequest.put(id, now);
        if (previous != null && now - previous < 500) return;

        if (text.equalsIgnoreCase("/start")) {
            if (!Database.hasPlayer(chatId, id)) {
                awaitingName.put(chatId + ":" + id, true);
                send(chatId, "Welcome! Please choose your leaderboard username.");
            } else sendMenu(chatId, "Welcome back! Choose an option:");
            return;
        }
        if (awaitingName.remove(chatId + ":" + id) != null) {
            if (text.startsWith("/")) { awaitingName.put(chatId + ":" + id, true); send(chatId, "Please enter a display name (or use /cancel)."); }
            else {
                try {
                    if (Database.hasPlayer(chatId, id)) {
                        Database.updatePlayerName(chatId, id, text);
                        sendMenu(chatId, "Your leaderboard name is now " + text + ".");
                    } else {
                        Database.createPlayer(chatId, id, text, user.getUserName(), msg.getChat().getType());
                        sendMenu(chatId, "Your leaderboard name is now " + text + ".");
                    }
                } catch (IllegalArgumentException e) { awaitingName.put(chatId + ":" + id, true); send(chatId, e.getMessage()); }
            }
            return;
        }
        if (text.equalsIgnoreCase("/submit") || text.equalsIgnoreCase("/wordle") || text.equalsIgnoreCase("/connections") || text.equalsIgnoreCase("/krillion") || text.equalsIgnoreCase("/chainle") || isGameMenuButton(text)) {
            String requestedGame = gameFromMenuButton(text);
            send(chatId, requestedGame == null
                    ? "Paste your copied Wordle, Connections, Krillion, or Chainle result here."
                    : "Paste your copied " + requestedGame + " result here.");
            return;
        }
        if (text.equalsIgnoreCase("/help") || text.contains("Help")) {
            send(chatId, "\u2699\uFE0F Menu options \u2699\uFE0F\n\nGame submission:\npaste a copied game result \uD83D\uDC7E\n\nToday's Leaderboards:\nwho's winning today \uD83C\uDFC6 \n\nWeekly Rankings:\nwho gets a free dinner on sunday \uD83D\uDE0B\n\nMy results:\nhow did you fare today \uD83E\uDD28\n\nChange Username:\nupdate your display name \uD83E\uDEAA");
            return;
        }
        if (text.equalsIgnoreCase("/setname") || text.contains("Change Username")) {
            awaitingName.put(chatId + ":" + id, true);
            send(chatId, "Enter your new leaderboard username.");
            return;
        }
        if (text.equalsIgnoreCase("/me") || text.contains("My Results")) {
            send(chatId, Database.personalResults(chatId, id));
            return;
        }
        if (text.equalsIgnoreCase("/today") || text.contains("Today's Leaderboards")) { send(chatId, RankingService.today(chatId)); return; }
        if (text.equalsIgnoreCase("/weekly") || text.contains("Weekly Rankings")) { send(chatId, RankingService.weekly(chatId)); return; }
        if (msg.getChat().isUserChat() && !text.startsWith("/")) {
            try {
                GameSubmission submission = SubmissionParser.parse(msg.getText());
                var groupChats = Database.groupChatsForPlayer(id);
                if (groupChats.isEmpty()) { send(chatId, "Your result was read, but you are not registered in any group. Send /start in each group where you want to participate."); return; }
                int saved = 0;
                for (long groupChat : groupChats) { Database.saveSubmission(groupChat, id, submission); saved++; }
                send(chatId, "Saved your " + submission.game() + " result to " + saved + " group ranking(s).");
            } catch (IllegalArgumentException e) { send(chatId, e.getMessage()); }
            return;
        }
        if (text.equalsIgnoreCase("/cancel")) { awaitingName.remove(chatId + ":" + id); sendMenu(chatId, "Cancelled."); }
        else if (Database.hasPlayer(chatId, id)) sendMenu(chatId, "Please choose an option from the menu.");
        else { awaitingName.put(chatId + ":" + id, true); send(chatId, "Please choose your leaderboard username first."); }
    }

    private void send(long chatId, String text) {
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text(text).build()); }
        catch (Exception e) { System.err.println("Could not send message: " + e.getMessage()); }
    }

    private void sendMenu(long chatId, String text) {
        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        keyboard.setResizeKeyboard(true);
        keyboard.setKeyboard(java.util.List.of(
                row("\uD83D\uDFE9 Wordle", "\uD83D\uDFEA Connections"),
                row("\uD83E\uDD90 Krillion", "\uD83D\uDD17 Chainle"),
                row("\uD83D\uDC51 Today's Leaderboards", "\uD83C\uDFC6 Weekly Rankings"),
                row("\uD83D\uDC64 My Results", "\uD83C\uDD94 Change Username"),
                row("\u2699\uFE0F Help")));
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text(text).replyMarkup(keyboard).build()); }
        catch (Exception e) { System.err.println("Could not send menu: " + e.getMessage()); }
    }

    private KeyboardRow row(String... labels) { 
        KeyboardRow row = new KeyboardRow(); 
        for (String label : labels) row.add(label); 
        return row; 
    }

    private boolean isGameMenuButton(String text) {
        return gameFromMenuButton(text) != null;
    }

    private String gameFromMenuButton(String text) {
        if (text.equals("🟩 Wordle") || text.equalsIgnoreCase("Submit Wordle")) return "Wordle";
        if (text.equals("🟪 Connections") || text.equalsIgnoreCase("Submit Connections")) return "Connections";
        if (text.equals("🦐 Krillion") || text.equalsIgnoreCase("Submit Krillion")) return "Krillion";
        if (text.equals("🔗 Chainle") || text.equalsIgnoreCase("Submit Chainle")) return "Chainle";
        return null;
    }
}
