package group_chat_games;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/** Builds the current weekly leaderboard for a single group. */
public final class WeeklyRankingService {
    private WeeklyRankingService() {}

    public static String current(long chatId) {
        LocalDate week = BusinessTime.currentWeekStart();
        RankingService.calculateWeekly(chatId, week);
        StringBuilder out = new StringBuilder("🏆 Weekly Leaderboard\nWeek: ")
                .append(week).append(" to ").append(week.plusDays(6)).append("\n\n");
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT p.username, r.total_points, r.rank FROM weekly_rankings r "
                             + "JOIN players p ON p.id=r.player_id WHERE r.week_start=? "
                             + "ORDER BY r.rank, p.username")) {
            statement.setString(1, week.toString());
            try (ResultSet results = statement.executeQuery()) {
                int count = 0;
                while (results.next()) {
                    if (count++ < 5) {
                        out.append(results.getInt("rank")).append(". ")
                                .append(results.getString("username")).append(" — ")
                                .append(results.getInt("total_points")).append(" points\n");
                    }
                }
                if (count == 0) out.append("No active members this week\n");
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return out.toString();
    }
}
