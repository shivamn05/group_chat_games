package group_chat_games;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Daily leaderboard and weekly scoring rules for one chat. */
public final class RankingService {
    private RankingService() {}

    public static String today(long chatId) {
        LocalDate date = BusinessTime.today();
        var activeGames = Database.activeGames(chatId);
        StringBuilder out = new StringBuilder("📊 Today's Leaderboards\n");
        for (String game : Game.codes()) {
            if (!Boolean.TRUE.equals(activeGames.get(game))) continue;
            out.append("\n").append(title(game)).append("\n");
            try (Connection c = Database.connect(chatId)) {
                String order = switch (game) {
                    case "wordle" -> "CASE WHEN is_win = 1 THEN 0 ELSE 1 END, guesses IS NULL, guesses ASC, submitted_at ASC";
                    case "connections" -> "categories_solved DESC, mistakes ASC, submitted_at ASC";
                    default -> "score DESC, submitted_at ASC";
                };
                String sql = "SELECT p.username, d.score, d.guesses, d.categories_solved, d.mistakes, d.is_win, d.submitted_at " +
                        "FROM daily_submissions d JOIN players p ON p.id=d.player_id WHERE d.game=? AND d.puzzle_date=? AND d.status='valid' ORDER BY " + order;
                try (PreparedStatement p = c.prepareStatement(sql)) {
                    p.setString(1, game); p.setString(2, date.toString());
                    try (ResultSet rs = p.executeQuery()) {
                        int rank = 0, total = 0;
                        while (rs.next()) {
                            total++; if (rank < 5) { rank++; out.append(rank).append(". ").append(rs.getString("username")).append(" — ").append(resultText(game, rs)).append("\n"); }
                        }
                        if (total == 0) out.append("No submissions yet.\n");
                        else out.append("Total players: ").append(total).append("\n");
                    }
                }
            } catch (SQLException e) { throw new IllegalStateException(e); }
        }
        return out.toString();
    }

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
            LocalDate date = BusinessTime.puzzleDate(game);
            int submitted = scalar(chatId, "SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'", game, date.toString());
            out.append("<b>").append(title(game)).append("</b>: ").append(submitted).append(" / ").append(registered).append(" submitted\n");
            if (Game.WORDLE.code().equals(game)) {
                int wins=scalar(chatId,"SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1",game,date.toString());
                out.append("Successful results: ").append(wins).append("\nDid not solve: ").append(submitted-wins).append("\nAverage guesses: ").append(decimal(chatId,"SELECT AVG(guesses) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1",game,date.toString())).append("\nBest result: ").append(valueOrText(chatId,"SELECT MIN(guesses) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1",game,date.toString(),"No wins")).append("\n\n");
            } else if (Game.CONNECTIONS.code().equals(game)) {
                int wins=scalar(chatId,"SELECT COUNT(*) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' AND is_win=1",game,date.toString());
                out.append("Completed puzzles: ").append(wins).append("\nIncomplete puzzles: ").append(submitted-wins).append("\nAverage categories solved: ").append(decimal(chatId,"SELECT AVG(categories_solved) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'",game,date.toString())).append("\nAverage mistakes: ").append(decimal(chatId,"SELECT AVG(mistakes) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'",game,date.toString())).append("\n\n");
            } else {
                out.append("Submissions: ").append(submitted).append("\nHighest score: ").append(valueOrText(chatId,"SELECT MAX(score) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'",game,date.toString(),"No scores")).append("\nAverage score: ").append(decimal(chatId,"SELECT AVG(score) FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid'",game,date.toString())).append("\n\n");
            }
        }
        calculateWeekly(chatId, week);
        String leader = scalarText(chatId,"SELECT p.username FROM weekly_rankings r JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank LIMIT 1",week.toString());
        out.append("<b>🏆 <u>Weekly Summary</u> 🏆</b>\n\nTotal submissions: ").append(scalar(chatId,"SELECT COUNT(*) FROM daily_submissions WHERE puzzle_date>=? AND puzzle_date<=? AND status='valid'",week.toString(),week.plusDays(6).toString())).append("\nActive players: ").append(activePlayers).append("\nCurrent weekly leader: ").append(leader == null ? "None" : escapeHtml(leader));
        return out.toString();
    }

    private static int scalar(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? results.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String scalarText(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? results.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String decimal(long chatId, String sql, String... args) {
        try (Connection connection = Database.connect(chatId);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next() || results.getObject(1) == null) return "0";
                return String.format(Locale.ROOT, "%.1f", results.getDouble(1));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String valueOrText(long chatId, String sql, String first, String second, String fallback) {
        String value = scalarText(chatId, sql, first, second);
        return value == null ? fallback : value;
    }

    private static void bind(PreparedStatement statement, String... args) throws SQLException {
        for (int index = 0; index < args.length; index++) statement.setString(index + 1, args[index]);
    }

    public static String weekly(long chatId) {
        LocalDate week = BusinessTime.currentWeekStart();
        calculateWeekly(chatId, week);
        StringBuilder out = new StringBuilder("🏆 Weekly Leaderboard\nWeek: ").append(week).append(" to ").append(week.plusDays(6)).append("\n\n");
        try (Connection c = Database.connect(chatId); PreparedStatement p = c.prepareStatement("SELECT p.username, r.total_points, r.rank FROM weekly_rankings r JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank, p.username")) {
            p.setString(1, week.toString());
            try (ResultSet rs = p.executeQuery()) {
                int count = 0; while (rs.next()) { if (count++ < 5) out.append(rs.getInt("rank")).append(". ").append(rs.getString("username")).append(" — ").append(rs.getInt("total_points")).append(" points\n"); }
                if (count == 0) out.append("No active members this week\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
        return out.toString();
    }

    public static String weeklyAnnouncement(long chatId, LocalDate weekStart) {
        calculateWeekly(chatId, weekStart);
        StringBuilder out = new StringBuilder("🏆 Weekly Leaderboard\n\n")
                .append("Group: ").append(Database.chatTitle(chatId)).append("\n")
                .append("Week: ").append(weekStart.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)))
                .append("–").append(weekStart.plusDays(6).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH))).append("\n\n");
        List<String> winners = new ArrayList<>();
        try (Connection c = Database.connect(chatId); PreparedStatement p = c.prepareStatement("SELECT p.username, r.total_points, r.rank FROM weekly_rankings r JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank, p.username")) {
            p.setString(1, weekStart.toString());
            try (ResultSet rs = p.executeQuery()) {
                int shown = 0;
                while (rs.next()) {
                    int rank = rs.getInt("rank");
                    if (shown++ < 5) {
                        out.append(rank).append(". ").append(rs.getString("username")).append(" — ").append(rs.getInt("total_points")).append(" points\n");
                        if (rank == 1) winners.add(rs.getString("username"));
                    }
                }
                if (shown == 0) out.append("No active members this week\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
        if (!winners.isEmpty()) {
            out.append("\nCongratulations to ").append(String.join(" and ", winners)).append("! 🎉\n");
        }
        out.append("\nThe new weekly period has started.\nGood luck everyone!");
        return out.toString();
    }

    public static String personalForPlayer(long telegramId) {
        var groups = Database.groupChatsForPlayer(telegramId);
        if (groups.isEmpty()) return "You are not registered in any group yet. Send /start in a group first.";
        StringBuilder out = new StringBuilder("📅 <b>Today's Results</b> 📅\n\n");
        appendGlobalResults(out, groups.get(0), telegramId);
        out.append("\n📊 <b>Daily Rankings</b> 📊\n");
        for (long chatId : groups) {
            out.append("\n<b><u>").append(escapeHtml(Database.chatTitle(chatId))).append("</u></b>\n\n");
            LocalDate week = BusinessTime.currentWeekStart();
            // Recalculate before opening the read connection below. SQLite permits
            // one writer, so keeping a read connection open here could block it.
            calculateWeekly(chatId, week);
            try (Connection c = Database.connect(chatId); PreparedStatement player = c.prepareStatement("SELECT id, username FROM players WHERE telegram_user_id=?")) {
                player.setLong(1, telegramId);
                try (ResultSet p = player.executeQuery()) {
                    if (!p.next()) continue;
                    long playerId = p.getLong("id");
                    for (String game : Game.codes()) {
                        String rank = dailyPosition(c, playerId, game, BusinessTime.puzzleDate(game));
                        out.append(title(game)).append(": ").append(rank).append("\n");
                    }
                }
            } catch (SQLException e) { throw new IllegalStateException(e); }
        }
        out.append("\n🏆 <b>Weekly Points</b> 🏆\n");
        for (long chatId : groups) {
            out.append("\n<b><u>").append(escapeHtml(Database.chatTitle(chatId))).append("</u></b>\n\n");
            LocalDate week = BusinessTime.currentWeekStart();
            calculateWeekly(chatId, week);
            try (Connection c = Database.connect(chatId); PreparedStatement player = c.prepareStatement("SELECT id FROM players WHERE telegram_user_id=?")) {
                player.setLong(1, telegramId);
                try (ResultSet p = player.executeQuery()) {
                    if (!p.next()) continue;
                    long playerId = p.getLong("id");
                    try (PreparedStatement points = c.prepareStatement("SELECT game, points FROM weekly_game_points WHERE player_id=? AND week_start=? ORDER BY game")) {
                        points.setLong(1, playerId); points.setString(2, week.toString());
                        try (ResultSet r = points.executeQuery()) {
                            while (r.next()) if (Boolean.TRUE.equals(Database.activeGames(chatId).get(r.getString("game")))) out.append(title(r.getString("game"))).append(": ").append(r.getInt("points")).append(" points\n");
                        }
                    }
                    try (PreparedStatement weekly = c.prepareStatement("SELECT rank, total_points FROM weekly_rankings WHERE player_id=? AND week_start=?")) {
                        weekly.setLong(1, playerId); weekly.setString(2, week.toString());
                        try (ResultSet w = weekly.executeQuery()) {
                            if (w.next()) out.append("Total: ").append(w.getInt("total_points")).append(" points\nWeekly position: ").append(w.getInt("rank")).append("\n");
                            else out.append("Total: 0 points\nWeekly position: not ranked\n");
                        }
                    }
                }
            } catch (SQLException e) { throw new IllegalStateException(e); }
        }
        return out.toString();
    }

    private static void appendGlobalResults(StringBuilder out, long chatId, long telegramId) {
        try (Connection c = Database.connect(chatId)) {
            for (String game : Game.codes()) {
                String result = "Not submitted";
                try (PreparedStatement p = c.prepareStatement("SELECT score, guesses, categories_solved, mistakes, is_win FROM daily_submissions d JOIN players pl ON pl.id=d.player_id WHERE pl.telegram_user_id=? AND d.game=? AND d.puzzle_date=?")) {
                    p.setLong(1, telegramId); p.setString(2, game); p.setString(3, BusinessTime.puzzleDate(game).toString());
                    try (ResultSet r = p.executeQuery()) { if (r.next()) result = resultText(game, r); }
                }
                out.append("<b>").append(title(game)).append("</b>\n").append(result).append("\n\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static String resultText(String game, ResultSet r) throws SQLException {
        if (Game.WORDLE.code().equals(game)) return r.getBoolean("is_win") ? r.getInt("guesses") + " guesses" : "Did not solve";
        if (Game.CONNECTIONS.code().equals(game)) return r.getInt("categories_solved") + " categories, " + r.getInt("mistakes") + " mistake" + (r.getInt("mistakes") == 1 ? "" : "s");
        return r.getInt("score") + " points";
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String dailyPosition(Connection c, long playerId, String game, LocalDate date) throws SQLException {
        String order = switch (game) {
            case "wordle" -> "CASE WHEN is_win = 1 THEN 0 ELSE 1 END, guesses IS NULL, guesses ASC, submitted_at ASC";
            case "connections" -> "categories_solved DESC, mistakes ASC, submitted_at ASC";
            default -> "score DESC, submitted_at ASC";
        };
        String sql = "SELECT player_id FROM daily_submissions WHERE game=? AND puzzle_date=? AND status='valid' ORDER BY " + order;
        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, game); p.setString(2, date.toString());
            int position = 0, total = 0;
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) { total++; if (rs.getLong(1) == playerId) position = total; }
            }
            return position == 0 ? "not submitted" : position + " / " + total;
        }
    }

    public static void calculateWeekly(long chatId, LocalDate week) {
        try (Connection c = Database.connect(chatId)) {
            var activeGames = Database.activeGames(chatId);
            c.setAutoCommit(false);
            try {
                Map<Long, String> games = new HashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT id, code FROM games"); ResultSet rs = p.executeQuery()) { while (rs.next()) games.put(rs.getLong("id"), rs.getString("code")); }
                Map<Long, EnumMap<Game, Integer>> points = new HashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT p.id player_id, d.game, d.guesses, d.is_win, d.score FROM players p LEFT JOIN daily_submissions d ON d.player_id=p.id AND d.puzzle_date>=? AND d.puzzle_date<=? AND d.status='valid'")) {
                    p.setString(1, week.toString()); p.setString(2, week.plusDays(6).toString());
                    try (ResultSet rs = p.executeQuery()) {
                        Map<Long, List<Integer>> krillionScores = new HashMap<>(), chainleScores = new HashMap<>(); Map<Long, Integer> wordle = new HashMap<>(), connections = new HashMap<>();
                        while (rs.next()) { long id=rs.getLong("player_id"); String game=rs.getString("game"); if (game==null || !Boolean.TRUE.equals(activeGames.get(game))) continue;
                            addWeeklyScore(id, game, rs, wordle, connections, krillionScores, chainleScores);
                        }
                        for (long id : allPlayerIds(c)) { EnumMap<Game,Integer> m=new EnumMap<>(Game.class); m.put(Game.WORDLE,wordle.getOrDefault(id,0)); m.put(Game.CONNECTIONS,Math.min(5,connections.getOrDefault(id,0))); m.put(Game.KRILLION,0); m.put(Game.CHAINLE,0); points.put(id,m); }
                        assignRankPoints(krillionScores, points, Game.KRILLION);
                        assignRankPoints(chainleScores, points, Game.CHAINLE);
                    }
                }
                try (PreparedStatement del=c.prepareStatement("DELETE FROM weekly_game_points WHERE week_start=?")) { del.setString(1,week.toString()); del.executeUpdate(); }
                saveWeeklyGamePoints(c, points, week);
                try (PreparedStatement del=c.prepareStatement("DELETE FROM weekly_rankings WHERE week_start=?")) { del.setString(1,week.toString()); del.executeUpdate(); }
                List<Map.Entry<Long,Integer>> totals=new ArrayList<>(); for(var e:points.entrySet()) { int total=e.getValue().values().stream().mapToInt(Integer::intValue).sum(); if(total>0) totals.add(Map.entry(e.getKey(),total)); } totals.sort((a,b)->Integer.compare(b.getValue(),a.getValue()));
                saveWeeklyRankings(c, totals, week);
                c.commit();
            } catch (Exception e) { c.rollback(); throw e; } finally { c.setAutoCommit(true); }
        } catch (Exception e) { throw new IllegalStateException("Could not calculate weekly rankings", e); }
    }

    private static void saveWeeklyGamePoints(Connection c, Map<Long, EnumMap<Game, Integer>> points, LocalDate week) throws SQLException {
        try (PreparedStatement ins = c.prepareStatement("INSERT INTO weekly_game_points(player_id,game,week_start,points,calculated_at) VALUES(?,?,?,?,?)")) {
            for (var player : points.entrySet()) {
                for (var game : player.getValue().entrySet()) {
                    ins.setLong(1, player.getKey());
                    ins.setString(2, game.getKey().code());
                    ins.setString(3, week.toString());
                    ins.setInt(4, game.getValue());
                    ins.setString(5, BusinessTime.nowUtc().toString());
                    ins.addBatch();
                }
            }
            ins.executeBatch();
        }
    }

    private static void addWeeklyScore(long playerId, String game, ResultSet rs,
                                       Map<Long, Integer> wordle,
                                       Map<Long, Integer> connections,
                                       Map<Long, List<Integer>> krillionScores,
                                       Map<Long, List<Integer>> chainleScores) throws SQLException {
        if (!rs.getBoolean("is_win") && (Game.WORDLE.code().equals(game) || Game.CONNECTIONS.code().equals(game))) return;
        if (Game.WORDLE.code().equals(game)) {
            int guesses = rs.getInt("guesses");
            wordle.merge(playerId, guesses <= 2 ? 3 : guesses <= 4 ? 2 : 1, Integer::sum);
        } else if (Game.CONNECTIONS.code().equals(game)) {
            connections.merge(playerId, 1, Integer::sum);
        } else if (Game.KRILLION.code().equals(game) && rs.getObject("score") != null) {
            krillionScores.computeIfAbsent(playerId, ignored -> new ArrayList<>()).add(rs.getInt("score"));
        } else if (Game.CHAINLE.code().equals(game) && rs.getObject("score") != null) {
            chainleScores.computeIfAbsent(playerId, ignored -> new ArrayList<>()).add(rs.getInt("score"));
        }
    }

    private static void saveWeeklyRankings(Connection c, List<Map.Entry<Long, Integer>> totals, LocalDate week) throws SQLException {
        try (PreparedStatement ins = c.prepareStatement("INSERT INTO weekly_rankings(player_id,week_start,total_points,rank) VALUES(?,?,?,?)")) {
            int rank = 0;
            int previous = -1;
            for (int i = 0; i < totals.size(); i++) {
                int total = totals.get(i).getValue();
                if (total != previous) rank = i + 1;
                previous = total;
                ins.setLong(1, totals.get(i).getKey());
                ins.setString(2, week.toString());
                ins.setInt(3, total);
                ins.setInt(4, rank);
                ins.addBatch();
            }
            ins.executeBatch();
        }
    }

    private static void assignRankPoints(Map<Long, List<Integer>> scores,
                                         Map<Long, EnumMap<Game, Integer>> points,
                                         Game target) {
        List<Map.Entry<Long, Integer>> totals = new ArrayList<>();
        for (var entry : scores.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                int total = entry.getValue().stream().mapToInt(Integer::intValue).sum();
                totals.add(Map.entry(entry.getKey(), total));
            }
        }
        totals.sort((left, right) -> Integer.compare(right.getValue(), left.getValue()));

        int previousScore = Integer.MIN_VALUE;
        int rank = 0;
        for (int index = 0; index < totals.size(); index++) {
            int score = totals.get(index).getValue();
            if (score != previousScore) rank = index + 1;
            points.get(totals.get(index).getKey()).put(target, rank <= 5 ? 6 - rank : 0);
            previousScore = score;
        }
    }

    private static List<Long> allPlayerIds(Connection c) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (Statement statement = c.createStatement();
             ResultSet results = statement.executeQuery("SELECT id FROM players WHERE is_active=1")) {
            while (results.next()) ids.add(results.getLong(1));
        }
        return ids;
    }
    private static String title(String game) { return Game.fromCode(game).title(); }
}
