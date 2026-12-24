package group_chat_games;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;

/** Builds HTML group statistics for one chat. */
public final class StatisticsService {
    private StatisticsService() {}

    public static String statistics(long chatId) {
        var active = Database.activeGames(chatId);
        int registered = scalar(chatId, "SELECT COUNT(*) FROM players WHERE chat_type IN ('group','supergroup') AND is_active=1");
        LocalDate week = BusinessTime.currentWeekStart();
        int activePlayers = scalar(chatId, "SELECT COUNT(DISTINCT player_id) FROM daily_submissions WHERE puzzle_date>=? AND puzzle_date<=? AND status='valid'", week.toString(), week.plusDays(6).toString());
        StringBuilder out = new StringBuilder("<b>📈 <u>Group Statistics</u> 📈</b>\n\n")
                .append("Registered players: ").append(registered).append("\n")
                .append("Active players this week: ").append(activePlayers).append("\n")
                .append("Active games: ").append(active.values().stream().filter(Boolean::booleanValue).count()).append("\n\n")
                .append("<b>🎮 Today’s Game Statistics 🎮</b>\n\n");
        for (String game : Game.codes()) {
            if (!Boolean.TRUE.equals(active.get(game))) continue;
            appendGameStatistics(out, chatId, game, registered);
        }
        RankingService.calculateWeekly(chatId, week);
        String leader = scalarText(chatId, "SELECT p.username FROM weekly_rankings r JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank LIMIT 1", week.toString());
        out.append("<b>🏆 <u>Weekly Summary</u> 🏆</b>\n\nTotal submissions: ")
                .append(scalar(chatId, "SELECT COUNT(*) FROM daily_submissions WHERE puzzle_date>=? AND puzzle_date<=? AND status='valid'", week.toString(), week.plusDays(6).toString()))
                .append("\nActive players: ").append(activePlayers)
                .append("\nCurrent weekly leader: ").append(leader == null ? "None" : escapeHtml(leader));
        return out.toString();
    }

    private static void appendGameStatistics(StringBuilder out, long chatId, String game, int registered) {
        LocalDate date = BusinessTime.puzzleDate(game);
        int submitted = scalar(chatId, "SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString());
        out.append("<b>").append(Game.fromCode(game).title()).append("</b>: ").append(submitted).append(" / ").append(registered).append(" submitted\n");
        if (Game.WORDLE.code().equals(game)) {
            int wins = scalar(chatId, "SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1", game, date.toString());
            out.append("Successful results: ").append(wins).append("\nDid not solve: ").append(submitted - wins)
                    .append("\nAverage guesses: ").append(decimal(chatId, "SELECT AVG(guesses) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1", game, date.toString()))
                    .append("\nBest result: ").append(valueOrText(chatId, "SELECT MIN(guesses) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1", game, date.toString(), "No wins")).append("\n\n");
        } else if (Game.CONNECTIONS.code().equals(game)) {
            int wins = scalar(chatId, "SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1", game, date.toString());
            out.append("Completed puzzles: ").append(wins).append("\nIncomplete puzzles: ").append(submitted - wins)
                    .append("\nAverage categories solved: ").append(decimal(chatId, "SELECT AVG(categories_solved) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString()))
                    .append("\nAverage mistakes: ").append(decimal(chatId, "SELECT AVG(mistakes) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString())).append("\n\n");
        } else {
            out.append("Submissions: ").append(submitted)
                    .append("\nHighest score: ").append(valueOrText(chatId, "SELECT MAX(score) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString(), "No scores"))
                    .append("\nAverage score: ").append(decimal(chatId, "SELECT AVG(score) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString())).append("\n\n");
        }
    }

    private static int scalar(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId); PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) { return results.next() ? results.getInt(1) : 0; }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }
    private static String scalarText(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId); PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) { return results.next() ? results.getString(1) : null; }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }
    private static String decimal(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId); PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) { return !results.next() || results.getObject(1) == null ? "0" : String.format(Locale.ROOT, "%.1f", results.getDouble(1)); }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }
    private static String valueOrText(long chatId, String sql, String first, String second, String fallback) { String value = scalarText(chatId, sql, first, second); return value == null ? fallback : value; }
    private static void bind(PreparedStatement statement, String... args) throws SQLException { for (int i = 0; i < args.length; i++) statement.setString(i + 1, args[i]); }
    private static String escapeHtml(String value) { return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
}
