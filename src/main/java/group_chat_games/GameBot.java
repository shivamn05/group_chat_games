package group_chat_games;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.Duration;
import java.time.ZonedDateTime;

import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

public class GameBot extends TelegramLongPollingBot {
    private final String token;
    private final Map<String, Boolean> awaitingName = new ConcurrentHashMap<>();
    private final Map<String, GameSubmission> pendingSubmissions = new ConcurrentHashMap<>();
    private final Map<String, String> expectedSubmissionGames = new ConcurrentHashMap<>();
    private final Map<Long, Long> lastRequest = new ConcurrentHashMap<>();
    private final WeeklyAnnouncementScheduler scheduler;

    public GameBot(String token) {
        this.token = token;
        this.scheduler = new WeeklyAnnouncementScheduler(this::runAnnouncementJob);
        scheduler.start();
    }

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
        if (update.hasCallbackQuery()) { handleGamesCallback(update); return; }
        if (update.hasMyChatMember()) { handleMembershipUpdate(update); return; }
        handleMessageUpdate(update);
    }

    private void handleMessageUpdate(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) return;
        var msg = update.getMessage();
        var user = msg.getFrom();
        long chatId = msg.getChatId();
        long id = user.getId();
        String text = normalizeCommand(msg.getText().trim());
        String conversationKey = conversationKey(chatId, id);
        MessageContext context = new MessageContext(chatId, id, text, msg.getText(), conversationKey,
                user.getUserName(), msg.getChat().getType(), !msg.getChat().isUserChat());
        Database.updatePlayerChatType(chatId, id, msg.getChat().getType());
        if (!msg.getChat().isUserChat()) Database.saveChatTitle(chatId, msg.getChat().getTitle());
        long now = System.currentTimeMillis();
        Long previous = lastRequest.put(id, now);
        if (previous != null && now - previous < 500) return;
        BotCommand command = BotCommand.from(text);

        if (command == BotCommand.START) {
            handleStart(context);
            return;
        }
        if (awaitingName.remove(conversationKey(chatId, id)) != null) {
            handleNameInput(context);
            return;
        }
        if (isConfirm(text)) {
            confirmSubmission(chatId, id, conversationKey);
            return;
        }
        if (isCancel(text)) {
            pendingSubmissions.remove(conversationKey);
            expectedSubmissionGames.remove(conversationKey);
            sendMenu(chatId, BotMessages.SUBMISSION_CANCELLED, !msg.getChat().isUserChat());
            return;
        }
        if (command == BotCommand.SUBMIT || command == BotCommand.WORDLE || command == BotCommand.CONNECTIONS || command == BotCommand.KRILLION || command == BotCommand.CHAINLE || isGameMenuButton(text)) {
            handleSubmissionCommand(context, command);
            return;
        }
        if ((command == BotCommand.HELP || text.contains("Help"))) {
            handleHelpCommand(chatId);
            return;
        }
        if (handleRankingCommand(context, command)) return;

        // In group chats, ignore ordinary replies and conversation messages.
        // Submissions and profile actions are private-chat only.
        if (!msg.getChat().isUserChat()) return;

        if (msg.getChat().isUserChat() && !text.startsWith("/")) {
            handlePrivateSubmission(context);
            return;
        }
        handleFallback(context);
    }

    private void handleMembershipUpdate(Update update) {
        var membership = update.getMyChatMember();
        long chatId = membership.getChat().getId();
        String oldStatus = membership.getOldChatMember().getStatus();
        String status = membership.getNewChatMember().getStatus();
        if ("left".equals(status) || "kicked".equals(status)) {
            Database.deleteChatDatabase(chatId);
        } else if ("member".equals(status) || "administrator".equals(status)) {
            Database.saveChatTitle(chatId, membership.getChat().getTitle());
            if ("left".equals(oldStatus) || "kicked".equals(oldStatus) || "restricted".equals(oldStatus)) {
                sendMenu(chatId, welcomeMessage(), true);
            }
        }
    }

    private void handleStart(MessageContext context) {
        long chatId = context.chatId();
        long userId = context.userId();
        String text = context.text();
        String telegramUsername = context.telegramUsername();
        String chatType = context.chatType();
        boolean groupChat = context.groupChat();
        if (Database.hasPlayer(chatId, userId)) {
            sendMenu(chatId, "Welcome back! Choose an option:", groupChat);
            return;
        }
        if (Database.hasGlobalProfile(userId)) {
            Database.createPlayer(chatId, userId, Database.globalName(userId), telegramUsername, chatType);
            sendMenu(chatId, "Welcome back! Your global leaderboard name is " + Database.globalName(userId) + ".", groupChat);
            return;
        }
        if (text.length() <= 6) {
            awaitingName.put(conversationKey(chatId, userId), true);
            send(chatId, BotMessages.CHOOSE_USERNAME);
            return;
        }
        try {
            Database.createPlayer(chatId, userId, text.substring(6).trim(), telegramUsername, chatType);
            sendMenu(chatId, "Your leaderboard name is now " + Database.globalName(userId) + ".", groupChat);
        } catch (IllegalArgumentException e) {
            send(chatId, e.getMessage());
        }
    }

    private void handleNameInput(MessageContext context) {
        long chatId = context.chatId();
        long userId = context.userId();
        String text = context.text();
        String telegramUsername = context.telegramUsername();
        String chatType = context.chatType();
        boolean groupChat = context.groupChat();
        String key = conversationKey(chatId, userId);
        if (text.startsWith("/")) {
            awaitingName.put(key, true);
            send(chatId, BotMessages.ENTER_DISPLAY_NAME);
            return;
        }
        try {
            if (Database.hasPlayer(chatId, userId)) {
                Database.updatePlayerName(chatId, userId, text);
            } else {
                Database.createPlayer(chatId, userId, text, telegramUsername, chatType);
            }
            sendMenu(chatId, "Your leaderboard name is now " + text + ".", groupChat);
        } catch (IllegalArgumentException e) {
            awaitingName.put(key, true);
            send(chatId, e.getMessage());
        }
    }

    private void handleSubmissionCommand(MessageContext context, BotCommand command) {
        long chatId = context.chatId();
        String conversationKey = context.conversationKey();
        String text = context.text();
        String requestedGame = gameFromMenuButton(text);
        if (requestedGame != null) {
            expectedSubmissionGames.put(conversationKey, requestedGame.toLowerCase());
        } else if (command == BotCommand.WORDLE) {
            expectedSubmissionGames.put(conversationKey, Game.WORDLE.code());
        } else if (command == BotCommand.CONNECTIONS) {
            expectedSubmissionGames.put(conversationKey, Game.CONNECTIONS.code());
        } else if (command == BotCommand.KRILLION) {
            expectedSubmissionGames.put(conversationKey, Game.KRILLION.code());
        } else if (command == BotCommand.CHAINLE) {
            expectedSubmissionGames.put(conversationKey, Game.CHAINLE.code());
        } else {
            expectedSubmissionGames.remove(conversationKey);
        }
        send(chatId, BotMessages.submissionPrompt(requestedGame));
    }

    private void handlePrivateSubmission(MessageContext context) {
        long chatId = context.chatId();
        String conversationKey = context.conversationKey();
        String rawText = context.rawText();
        try {
            String expectedGame = expectedSubmissionGames.get(conversationKey);
            String detectedGame = SubmissionParser.detectGame(rawText);
            if (expectedGame != null && detectedGame != null && !expectedGame.equals(detectedGame)) {
                sendWrongGameMessage(chatId, expectedGame);
                return;
            }
            GameSubmission submission = SubmissionParser.parse(rawText);
            if (expectedGame != null && !expectedGame.equals(submission.game())) {
                sendWrongGameMessage(chatId, expectedGame);
                return;
            }
            pendingSubmissions.put(conversationKey, submission);
            sendConfirmation(chatId, submission);
        } catch (IllegalArgumentException e) {
            send(chatId, e.getMessage());
        }
    }

    private void sendWrongGameMessage(long chatId, String expectedGame) {
        send(chatId, BotMessages.wrongGame(displayGame(expectedGame)));
    }

    private void handleHelpCommand(long chatId) {
        sendHtml(chatId, "⚙️ <b><u>Menu options</u></b> ⚙️\n\n" +
                "<b>Game submission:</b>\npaste a copied game result 👾\n\n" +
                "<b>Today's Leaderboards:</b>\nwho's winning today 🏆\n\n" +
                "<b>Weekly Rankings:</b>\nwho gets a free dinner on sunday 😋\n\n" +
                "<b>My results:</b>\nhow did you fare today 🤨\n\n" +
                "<b>Change Username:</b>\nupdate your display name 🪪\n\n" +
                "💯 <b><u>Scoring system</u></b> 💯\n\n" +
                "<b>🟩 Wordle</b>\n1–2 guesses: 3 points\n3–4 guesses: 2 points\n5–6 guesses: 1 point\nDid not solve: 0 points\n\n" +
                "<b>🟪 Connections</b>\nWeekly points are based on completed puzzles:\n5+ wins: 5 points\n4 wins: 4 points\n3 wins: 3 points\n2 wins: 2 points\n1 win: 1 point\n0 wins: 0 points\n\n" +
                "<b>🦐 Krillion &amp; 🔗 Chainle</b>\nWeekly ranking:\n1st: 5 points\n2nd: 4 points\n3rd: 3 points\n4th: 2 points\n5th: 1 point\n6th or lower: 0 points");
    }

    private void handleFallback(MessageContext context) {
        long chatId = context.chatId();
        long userId = context.userId();
        String text = context.text();
        boolean groupChat = context.groupChat();
        if (BotCommand.from(text) == BotCommand.CANCEL) {
            awaitingName.remove(conversationKey(chatId, userId));
            sendMenu(chatId, BotMessages.CANCELLED, groupChat);
        } else if (Database.hasPlayer(chatId, userId)) {
            sendMenu(chatId, BotMessages.CHOOSE_MENU_OPTION, groupChat);
        } else {
            awaitingName.put(conversationKey(chatId, userId), true);
            send(chatId, BotMessages.CHOOSE_USERNAME_FIRST);
        }
    }

    private boolean handleRankingCommand(MessageContext context, BotCommand command) {
        long chatId = context.chatId();
        long userId = context.userId();
        String text = context.text();
        boolean groupChat = context.groupChat();
        if (command == BotCommand.GAMES && groupChat) {
            showGamesMenu(chatId, userId);
            return true;
        }
        if (command == BotCommand.CHANGE_ID && !groupChat) {
            send(chatId, BotMessages.CHANGE_ID_GROUP_ONLY);
            return true;
        }
        if (command == BotCommand.CHANGE_ID && text.length() > "/changeid".length()) {
            String newName = text.substring("/changeid".length()).trim();
            handleNameInput(new MessageContext(chatId, userId, newName, newName,
                    context.conversationKey(), context.telegramUsername(), context.chatType(), groupChat));
            return true;
        }
        if (command == BotCommand.SET_NAME || command == BotCommand.CHANGE_ID || text.contains("Change Username")) {
            awaitingName.put(conversationKey(chatId, userId), true);
            send(chatId, BotMessages.ENTER_USERNAME);
            return true;
        }
        if (command == BotCommand.ME || text.contains("My Results")) {
            sendHtml(chatId, RankingService.personalForPlayer(userId));
            return true;
        }
        if (command == BotCommand.TODAY || command == BotCommand.DAILY || text.contains("Today's Leaderboards")) {
            send(chatId, RankingService.today(chatId));
            return true;
        }
        if (command == BotCommand.WEEKLY || text.contains("Weekly Rankings")) {
            send(chatId, RankingService.weekly(chatId));
            return true;
        }
        if (command == BotCommand.STATISTICS && groupChat) {
            sendHtml(chatId, RankingService.statistics(chatId));
            return true;
        }
        return false;
    }

    private String conversationKey(long chatId, long userId) {
        return chatId + ":" + userId;
    }

    private void send(long chatId, String text) {
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text(text).build()); }
        catch (Exception e) { System.err.println("Could not send message: " + e.getMessage()); }
    }

    private void sendHtml(long chatId, String text) {
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text(text).parseMode("HTML").build()); }
        catch (Exception e) { System.err.println("Could not send formatted message: " + e.getMessage()); }
    }

    private void sendMenu(long chatId, String text, boolean groupChat) {
        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        keyboard.setResizeKeyboard(true);
        if (groupChat) {
            keyboard.setKeyboard(new java.util.ArrayList<>(java.util.List.of(row("/daily", "/weekly", "/statistics"))));
            keyboard.getKeyboard().add(row("/games"));
            keyboard.getKeyboard().add(row("/changeID"));
        } else {
            keyboard.setKeyboard(java.util.List.of(
                    row("\uD83D\uDFE9 Wordle", "\uD83D\uDFEA Connections"),
                    row("\uD83E\uDD90 Krillion", "\uD83D\uDD17 Chainle"),
                    row("\uD83D\uDC64 My Results"),
                    row("\u2699\uFE0F Help")));
        }
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text(text).replyMarkup(keyboard).build()); }
        catch (Exception e) { System.err.println("Could not send menu: " + e.getMessage()); }
    }

    private KeyboardRow row(String... labels) { 
        KeyboardRow row = new KeyboardRow(); 
        for (String label : labels) row.add(label); 
        return row; 
    }

    private void showGamesMenu(long chatId, long userId) {
        if (!isAdmin(chatId, userId)) { send(chatId, BotMessages.ADMIN_ONLY_GAMES); return; }
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        java.util.List<java.util.List<InlineKeyboardButton>> rows = new java.util.ArrayList<>();
        for (var game : Database.activeGames(chatId).entrySet()) rows.add(java.util.List.of(InlineKeyboardButton.builder().text((game.getValue()?"✅ ":"⬜ ")+game.getKey()).callbackData("game:"+game.getKey()).build()));
        rows.add(java.util.List.of(InlineKeyboardButton.builder().text("💾 Save").callbackData("games:save").build())); markup.setKeyboard(rows);
        try { execute(SendMessage.builder().chatId(String.valueOf(chatId)).text("🎮 Select the active games for this group:").replyMarkup(markup).build()); } catch(Exception e){System.err.println(e.getMessage());}
    }

    private boolean isAdmin(long chatId, long userId) {
        try { var member=execute(GetChatMember.builder().chatId(String.valueOf(chatId)).userId(userId).build()); return "administrator".equals(member.getStatus()) || "creator".equals(member.getStatus()); }
        catch(Exception e){return false;}
    }

    private void handleGamesCallback(Update update) {
        var callback=update.getCallbackQuery(); String data=callback.getData(); long chatId=callback.getMessage().getChatId(); long userId=callback.getFrom().getId();
        if (!data.startsWith("game:") && !data.equals("games:save")) return;
        if (!isAdmin(chatId,userId)) { send(chatId, BotMessages.ADMIN_ONLY_GAMES); return; }
        if (data.startsWith("game:")) {
            String game=data.substring(5); var active=Database.activeGames(chatId);
            try { Database.setGameActive(chatId,game,!active.get(game)); showGamesMenu(chatId,userId); }
            catch (IllegalArgumentException e) {
                send(chatId,e.getMessage());
            }
        }
        else send(chatId, BotMessages.GAMES_SAVED);
    }

    private void runAnnouncementJob() {
        try {
            var now = ZonedDateTime.now(BusinessTime.ZONE);
            System.out.println("Weekly announcement job started at " + now);
            var weekStart = BusinessTime.weekStart(now.toLocalDate());
            for (long chatId : Database.allGroupChats()) {
                if (!Database.claimWeeklyAnnouncement(chatId, weekStart)) continue;
                send(chatId, RankingService.weeklyAnnouncement(chatId, weekStart));
            }
            System.out.println("Weekly announcement job completed at " + ZonedDateTime.now(BusinessTime.ZONE));
        } catch (Exception e) { System.err.println("Could not calculate weekly rankings: " + e.getMessage()); }
        finally { scheduler.scheduleNext(); }
    }


    private String welcomeMessage() {
        return "👋 Welcome to GroupChatGameBot!\n\n" +
                "This bot tracks our daily and weekly scores for:\n\n" +
                "🟩 Wordle\n\n" +
                "🟪 Connections\n\n" +
                "🦐 Krillion\n\n" +
                "🔗 Chainle\n\n" +
                "To join this group’s leaderboard, send:\n\n" +
                "/start username\n\n" +
                "Your leaderboard name is shared across all groups where you participate.\n\n" +
                "To submit your results:\n\n" +
                "1. Open a private chat with this bot.\n\n" +
                "2. Send /start once.\n\n" +
                "3. Tap the game button or send /submit.\n\n" +
                "4. Paste your copied game result.\n\n" +
                "5. Tap ✅ Confirm.\n\n" +
                "Your submission will be added automatically to every group where you have joined the leaderboard.\n\n" +
                "Group commands:\n\n" +
                "📊 /daily — Show today’s leaderboards\n\n" +
                "🏆 /weekly — Show the current weekly rankings\n\n" +
                "📈 /statistics — Show group statistics\n\n" +
                "Game selection:\n\n" +
                "Group administrators can use /games to choose which games are active in this group.\n\n" +
                "Inactive games will not appear in this group’s daily rankings, weekly rankings, statistics, or weekly announcements.\n\n" +
                "Game selection only affects this group. Other groups can have different active games.\n\n" +
                "You can also use the buttons below.";
    }

    private boolean isConfirm(String text) { return "✅ Confirm".equals(text); }
    private boolean isCancel(String text) { return "❌ Cancel".equals(text) || "/cancel".equalsIgnoreCase(text); }

    /** Telegram may address a group command as /command@BotUsername. */
    static String normalizeCommand(String text) {
        return text.replaceFirst("^(/[^\\s@]+)@[^\\s]+(?=\\s|$)", "$1");
    }

    private String displayGame(String game) {
        return Game.isKnown(game) ? Game.fromCode(game).displayName() : "the selected game";
    }

    private void sendConfirmation(long chatId, GameSubmission submission) {
        String result = switch (submission.game()) {
            case "wordle" -> submission.win() ? submission.guesses() + " guesses" : "Did not solve";
            case "connections" -> submission.categoriesSolved() + " categories, " + submission.mistakes() + " mistakes";
            default -> submission.score() + " points";
        };
        ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
        keyboard.setResizeKeyboard(true);
        keyboard.setOneTimeKeyboard(true);
        keyboard.setKeyboard(java.util.List.of(row("✅ Confirm", "❌ Cancel")));
        try {
            execute(SendMessage.builder().chatId(String.valueOf(chatId))
                    .text(BotMessages.confirmation(submission, result))
                    .replyMarkup(keyboard).build());
        } catch (Exception e) { System.err.println("Could not send confirmation: " + e.getMessage()); }
    }

    private void confirmSubmission(long chatId, long telegramId, String conversationKey) {
        GameSubmission submission = pendingSubmissions.remove(conversationKey);
        if (submission == null) {
            expectedSubmissionGames.remove(conversationKey);
            sendMenu(chatId, BotMessages.NO_PENDING_SUBMISSION, false);
            return;
        }
        expectedSubmissionGames.remove(conversationKey);
        try {
            // Always preserve the confirmed result globally, even when the user
            // has not joined a group yet. Group databases can be backfilled later.
            Database.saveGlobalSubmission(telegramId, submission);
            var groupChats = Database.groupChatsForPlayer(telegramId);
            if (groupChats.isEmpty()) {
                sendMenu(chatId, BotMessages.unregisteredSubmission(), false);
                return;
            }
            int saved = 0;
            for (long groupChat : groupChats) { Database.saveSubmission(groupChat, telegramId, submission); saved++; }
            sendMenu(chatId, BotMessages.savedSubmission(submission.game(), saved), false);
        } catch (IllegalArgumentException e) { sendMenu(chatId, e.getMessage(), false); }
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
