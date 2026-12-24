package group_chat_games;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the final weekly announcement for a group. */
public final class WeeklyAnnouncementService {
    private WeeklyAnnouncementService() {}

    public static String announce(long chatId, LocalDate weekStart) {
        RankingService.calculateWeekly(chatId, weekStart);
        StringBuilder out = new StringBuilder("🏆 Weekly Leaderboard\n\n")
                .append("Group: ").append(Database.chatTitle(chatId)).append("\n")
                .append("Week: ").append(weekStart.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)))
                .append("–").append(weekStart.plusDays(6).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))).append("\n\n");
        List<String> winners = new ArrayList<>();
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT p.username, r.total_points, r.rank FROM weekly_rankings r "
                             + "JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank, p.username")) {
            statement.setString(1, weekStart.toString());
            try (ResultSet results = statement.executeQuery()) {
                int shown = 0;
                while (results.next()) {
                    int rank = results.getInt("rank");
                    if (shown++ < 5) {
                        out.append(rank).append(". ").append(results.getString("username"))
                                .append(" — ").append(results.getInt("total_points")).append(" points\n");
                        if (rank == 1) winners.add(results.getString("username"));
                    }
                }
                if (shown == 0) out.append("No active members this week\n");
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        if (!winners.isEmpty()) out.append("\nCongratulations to ").append(String.join(" and ", winners)).append("! 🎉\n");
        return out.append("\nThe new weekly period has started.\nGood luck everyone!").toString();
    }
}
