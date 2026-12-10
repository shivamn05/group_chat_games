package group_chat_games;

import io.github.cdimascio.dotenv.Dotenv;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class Main {
    public static void main(String[] args) throws TelegramApiException {
        // API token reading
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        String token = dotenv.get("TELEGRAM_BOT_TOKEN", dotenv.get("API_TOKEN"));
        if (token == null || token.isBlank()) throw new IllegalStateException("Set TELEGRAM_BOT_TOKEN in .env or the environment");

        // instantiating GameBot
        TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
        botsApi.registerBot(new GameBot(token));
    }
}
