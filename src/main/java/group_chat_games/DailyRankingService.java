package group_chat_games;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/** Builds the daily leaderboard for a single group. */
public final class DailyRankingService {
    private DailyRankingService() {}

    public static String today(long chatId) {
        LocalDate date = BusinessTime.today();
        var activeGames = Database.activeGames(chatId);
        StringBuilder out = new StringBuilder("📊 Today's Leaderboards\n");
        for (String game : Game.codes()) {
            if (!Boolean.TRUE.equals(activeGames.get(game))) continue;
            out.append("\n").append(title(game)).append("\n");
            appendGameLeaderboard(out, chatId, game, date);
        }
        return out.toString();
    }

    private static void appendGameLeaderboard(StringBuilder out, long chatId, String game, LocalDate date) {
        String order = switch (game) {
            case "wordle" -> "CASE WHEN is_win = 1 THEN 0 ELSE 1 END, guesses IS NULL, guesses ASC, submitted_at ASC";
            case "connections" -> "categories_solved DESC, mistakes ASC, submitted_at ASC";
            default -> "score DESC, submitted_at ASC";
        };
        String sql = "SELECT p.username, d.score, d.guesses, d.categories_solved, d.mistakes, d.is_win, d.submitted_at "
                + "FROM daily_submissions d JOIN players p ON p.id=d.player_id "
                + "WHERE d.game=? AND d.puzzle_date=? AND d.status='valid' ORDER BY " + order;
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, game);
            statement.setString(2, date.toString());
            try (ResultSet results = statement.executeQuery()) {
                int rank = 0;
                int total = 0;
                while (results.next()) {
                    total++;
                    if (rank < 5) {
                        rank++;
                        out.append(rank).append(". ").append(results.getString("username"))
                                .append(" — ").append(resultText(game, results)).append("\n");
                    }
                }
                if (total == 0) out.append("No submissions yet.\n");
                else out.append("Total players: ").append(total).append("\n");
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String resultText(String game, ResultSet results) throws SQLException {
        if (Game.WORDLE.code().equals(game)) {
            return results.getBoolean("is_win") ? results.getInt("guesses") + " guesses" : "Did not solve";
        }
        if (Game.CONNECTIONS.code().equals(game)) {
            int mistakes = results.getInt("mistakes");
            return results.getInt("categories_solved") + " categories, " + mistakes
                    + " mistake" + (mistakes == 1 ? "" : "s");
        }
        return results.getInt("score") + " points";
    }

    private static String title(String game) {
        return Game.fromCode(game).title();
    }
}
