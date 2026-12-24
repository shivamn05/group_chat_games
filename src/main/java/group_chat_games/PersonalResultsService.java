package group_chat_games;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/** Builds a player's personal results across all groups. */
public final class PersonalResultsService {
    private PersonalResultsService() {}

    public static String resultsFor(long telegramId) {
        var groups = Database.groupChatsForPlayer(telegramId);
        if (groups.isEmpty()) return "You are not registered in any group yet. Send /start in a group first.";
        StringBuilder out = new StringBuilder("📅 <b>Today's Results</b> 📅\n\n");
        appendGlobalResults(out, groups.get(0), telegramId);
        out.append("\n📊 <b>Daily Rankings</b> 📊\n");
        for (long chatId : groups) appendDailyRankings(out, chatId, telegramId);
        out.append("\n🏆 <b>Weekly Points</b> 🏆\n");
        for (long chatId : groups) appendWeeklyPoints(out, chatId, telegramId);
        return out.toString();
    }

    private static void appendDailyRankings(StringBuilder out, long chatId, long telegramId) {
        out.append("\n<b><u>").append(escapeHtml(Database.chatTitle(chatId))).append("</u></b>\n\n");
        LocalDate week = BusinessTime.currentWeekStart();
        RankingService.calculateWeekly(chatId, week);
        try (Connection connection = Database.connect(chatId);
             PreparedStatement player = connection.prepareStatement("SELECT id FROM players WHERE telegram_user_id=?")) {
            player.setLong(1, telegramId);
            try (ResultSet result = player.executeQuery()) {
                if (!result.next()) return;
                long playerId = result.getLong("id");
                for (String game : Game.codes()) out.append(Game.fromCode(game).title()).append(": ")
                        .append(dailyPosition(connection, playerId, game, BusinessTime.puzzleDate(game))).append("\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static void appendWeeklyPoints(StringBuilder out, long chatId, long telegramId) {
        out.append("\n<b><u>").append(escapeHtml(Database.chatTitle(chatId))).append("</u></b>\n\n");
        LocalDate week = BusinessTime.currentWeekStart();
        RankingService.calculateWeekly(chatId, week);
        try (Connection connection = Database.connect(chatId);
             PreparedStatement player = connection.prepareStatement("SELECT id FROM players WHERE telegram_user_id=?")) {
            player.setLong(1, telegramId);
            try (ResultSet result = player.executeQuery()) {
                if (!result.next()) return;
                long playerId = result.getLong("id");
                appendGamePoints(out, connection, chatId, playerId, week);
                appendWeeklyPosition(out, connection, playerId, week);
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static void appendGamePoints(StringBuilder out, Connection connection, long chatId, long playerId, LocalDate week) throws SQLException {
        try (PreparedStatement points = connection.prepareStatement("SELECT game, points FROM weekly_game_points WHERE player_id=? AND week_start=? ORDER BY game")) {
            points.setLong(1, playerId); points.setString(2, week.toString());
            try (ResultSet result = points.executeQuery()) {
                while (result.next()) if (Boolean.TRUE.equals(Database.activeGames(chatId).get(result.getString("game")))) {
                    out.append(Game.fromCode(result.getString("game")).title()).append(": ").append(result.getInt("points")).append(" points\n");
                }
            }
        }
    }

    private static void appendWeeklyPosition(StringBuilder out, Connection connection, long playerId, LocalDate week) throws SQLException {
        try (PreparedStatement weekly = connection.prepareStatement("SELECT rank, total_points FROM weekly_rankings WHERE player_id=? AND week_start=?")) {
            weekly.setLong(1, playerId); weekly.setString(2, week.toString());
            try (ResultSet result = weekly.executeQuery()) {
                if (result.next()) out.append("Total: ").append(result.getInt("total_points")).append(" points\nWeekly position: ").append(result.getInt("rank")).append("\n");
                else out.append("Total: 0 points\nWeekly position: not ranked\n");
            }
        }
    }

    private static void appendGlobalResults(StringBuilder out, long chatId, long telegramId) {
        try (Connection connection = Database.connect(chatId)) {
            for (String game : Game.codes()) {
                String resultText = "Not submitted";
                try (PreparedStatement statement = connection.prepareStatement("SELECT score, guesses, categories_solved, mistakes, is_win FROM daily_submissions d JOIN players pl ON pl.id=d.player_id WHERE pl.telegram_user_id=? AND d.game=? AND d.puzzle_date=?")) {
                    statement.setLong(1, telegramId); statement.setString(2, game); statement.setString(3, BusinessTime.puzzleDate(game).toString());
                    try (ResultSet result = statement.executeQuery()) { if (result.next()) resultText = Game.fromCode(game).resultText(result.getBoolean("is_win"), result.getInt("guesses"), result.getInt("categories_solved"), result.getInt("mistakes"), result.getInt("score")); }
                }
                out.append("<b>").append(Game.fromCode(game).title()).append("</b>\n").append(resultText).append("\n\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static String dailyPosition(Connection connection, long playerId, String game, LocalDate date) throws SQLException {
        String sql = "SELECT player_id FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' ORDER BY " + Game.fromCode(game).dailyOrder();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, game); statement.setString(2, date.toString());
            int position = 0, total = 0;
            try (ResultSet results = statement.executeQuery()) { while (results.next()) { total++; if (results.getLong(1) == playerId) position = total; } }
            return position == 0 ? "not submitted" : position + " / " + total;
        }
    }

    private static String escapeHtml(String value) { return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
}
