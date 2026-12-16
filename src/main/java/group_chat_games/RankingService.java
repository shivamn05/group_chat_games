package group_chat_games;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Daily leaderboard and weekly scoring rules for one chat. */
public final class RankingService {
    private RankingService() {}

    public static String today(long chatId) {
        LocalDate date = BusinessTime.today();
        StringBuilder out = new StringBuilder("📊 Today's Leaderboards\n");
        for (String game : List.of("wordle", "connections", "krillion", "chainle")) {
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

    public static String weekly(long chatId) {
        LocalDate week = BusinessTime.currentWeekStart();
        calculateWeekly(chatId, week);
        StringBuilder out = new StringBuilder("🏆 Weekly Leaderboard\nWeek: ").append(week).append(" to ").append(week.plusDays(6)).append("\n\n");
        try (Connection c = Database.connect(chatId); PreparedStatement p = c.prepareStatement("SELECT p.username, r.total_points, r.rank FROM weekly_rankings r JOIN players p ON p.id=r.player_id WHERE r.week_start=? ORDER BY r.rank, p.username")) {
            p.setString(1, week.toString());
            try (ResultSet rs = p.executeQuery()) {
                int count = 0; while (rs.next()) { if (count++ < 5) out.append(rs.getInt("rank")).append(". ").append(rs.getString("username")).append(" — ").append(rs.getInt("total_points")).append(" points\n"); }
                if (count == 0) out.append("No submissions yet.\n");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
        return out.toString();
    }

    public static String personalForPlayer(long telegramId) {
        var groups = Database.groupChatsForPlayer(telegramId);
        if (groups.isEmpty()) return "You are not registered in any group yet. Send /start in a group first.";
        StringBuilder out = new StringBuilder("👤 Your personal rankings\n");
        for (long chatId : groups) {
            out.append("\n").append(Database.chatTitle(chatId)).append("\n");
            LocalDate week = BusinessTime.currentWeekStart();
            // Recalculate before opening the read connection below. SQLite permits
            // one writer, so keeping a read connection open here could block it.
            calculateWeekly(chatId, week);
            try (Connection c = Database.connect(chatId); PreparedStatement player = c.prepareStatement("SELECT id, username FROM players WHERE telegram_user_id=?")) {
                player.setLong(1, telegramId);
                try (ResultSet p = player.executeQuery()) {
                    if (!p.next()) continue;
                    long playerId = p.getLong("id");
                    out.append("Name: ").append(p.getString("username")).append("\n");
                    for (String game : List.of("wordle", "connections", "krillion", "chainle")) {
                        String rank = dailyPosition(c, playerId, game, BusinessTime.puzzleDate(game));
                        out.append(title(game)).append(": ").append(rank).append("\n");
                    }
                    try (PreparedStatement weekly = c.prepareStatement("SELECT rank, total_points FROM weekly_rankings WHERE player_id=? AND week_start=?")) {
                        weekly.setLong(1, playerId); weekly.setString(2, week.toString());
                        try (ResultSet w = weekly.executeQuery()) {
                            if (w.next()) out.append("Weekly: ").append(w.getInt("rank")).append(" place, ").append(w.getInt("total_points")).append(" points\n");
                            else out.append("Weekly: no points yet\n");
                        }
                    }
                }
            } catch (SQLException e) { throw new IllegalStateException(e); }
        }
        return out.toString();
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
            c.setAutoCommit(false);
            try {
                Map<Long, String> games = new HashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT id, code FROM games"); ResultSet rs = p.executeQuery()) { while (rs.next()) games.put(rs.getLong("id"), rs.getString("code")); }
                Map<Long, EnumMap<Game, Integer>> points = new HashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT p.id player_id, d.game, d.guesses, d.is_win, d.score FROM players p LEFT JOIN daily_submissions d ON d.player_id=p.id AND d.puzzle_date>=? AND d.puzzle_date<=? AND d.status='valid'")) {
                    p.setString(1, week.toString()); p.setString(2, week.plusDays(6).toString());
                    try (ResultSet rs = p.executeQuery()) {
                        Map<Long, List<Integer>> krillionScores = new HashMap<>(), chainleScores = new HashMap<>(); Map<Long, Integer> wordle = new HashMap<>(), connections = new HashMap<>();
                        while (rs.next()) { long id=rs.getLong("player_id"); String game=rs.getString("game"); if (game==null) continue;
                            if ("wordle".equals(game) && rs.getBoolean("is_win")) { int g=rs.getInt("guesses"); wordle.merge(id, g<=2?3:g<=4?2:1, Integer::sum); }
                            if ("connections".equals(game) && rs.getBoolean("is_win")) connections.merge(id, 1, Integer::sum);
                            if ("krillion".equals(game) && rs.getObject("score")!=null) krillionScores.computeIfAbsent(id,k->new ArrayList<>()).add(rs.getInt("score"));
                            if ("chainle".equals(game) && rs.getObject("score")!=null) chainleScores.computeIfAbsent(id,k->new ArrayList<>()).add(rs.getInt("score"));
                        }
                        for (long id : allPlayerIds(c)) { EnumMap<Game,Integer> m=new EnumMap<>(Game.class); m.put(Game.WORDLE,wordle.getOrDefault(id,0)); m.put(Game.CONNECTIONS,Math.min(5,connections.getOrDefault(id,0))); m.put(Game.KRILLION,0); m.put(Game.CHAINLE,0); points.put(id,m); }
                        assignRankPoints(krillionScores, points, Game.KRILLION);
                        assignRankPoints(chainleScores, points, Game.CHAINLE);
                    }
                }
                try (PreparedStatement del=c.prepareStatement("DELETE FROM weekly_game_points WHERE week_start=?")) { del.setString(1,week.toString()); del.executeUpdate(); }
                try (PreparedStatement ins=c.prepareStatement("INSERT INTO weekly_game_points(player_id,game,week_start,points,calculated_at) VALUES(?,?,?,?,?)")) {
                    for (var e:points.entrySet()) for (var g:e.getValue().entrySet()) { ins.setLong(1,e.getKey()); ins.setString(2,g.getKey().code); ins.setString(3,week.toString()); ins.setInt(4,g.getValue()); ins.setString(5,BusinessTime.nowUtc().toString()); ins.addBatch(); } ins.executeBatch();
                }
                try (PreparedStatement del=c.prepareStatement("DELETE FROM weekly_rankings WHERE week_start=?")) { del.setString(1,week.toString()); del.executeUpdate(); }
                List<Map.Entry<Long,Integer>> totals=new ArrayList<>(); for(var e:points.entrySet()) totals.add(Map.entry(e.getKey(),e.getValue().values().stream().mapToInt(Integer::intValue).sum())); totals.sort((a,b)->Integer.compare(b.getValue(),a.getValue()));
                try (PreparedStatement ins=c.prepareStatement("INSERT INTO weekly_rankings(player_id,week_start,total_points,rank) VALUES(?,?,?,?)")) { int rank=0, previous=-1; for(int i=0;i<totals.size();i++){int total=totals.get(i).getValue(); if(total!=previous) rank=i+1; previous=total; ins.setLong(1,totals.get(i).getKey()); ins.setString(2,week.toString()); ins.setInt(3,total); ins.setInt(4,rank); ins.addBatch();} ins.executeBatch(); }
                c.commit();
            } catch (Exception e) { c.rollback(); throw e; } finally { c.setAutoCommit(true); }
        } catch (Exception e) { throw new IllegalStateException("Could not calculate weekly rankings", e); }
    }

    private static void assignRankPoints(Map<Long,List<Integer>> scores, Map<Long,EnumMap<Game,Integer>> points, Game target) { List<Map.Entry<Long,Integer>> list=new ArrayList<>(); for(var e:scores.entrySet()) if(!e.getValue().isEmpty()) list.add(Map.entry(e.getKey(),e.getValue().stream().mapToInt(Integer::intValue).sum())); list.sort((a,b)->Integer.compare(b.getValue(),a.getValue())); for(int i=0;i<list.size();i++) points.get(list.get(i).getKey()).put(target, i<5?5-i:0); }
    private static List<Long> allPlayerIds(Connection c) throws SQLException { List<Long> ids=new ArrayList<>(); try(Statement s=c.createStatement(); ResultSet r=s.executeQuery("SELECT id FROM players WHERE is_active=1")){while(r.next())ids.add(r.getLong(1));} return ids; }
    private static String title(String g){return switch(g){case "wordle"->"🟩 Wordle";case "connections"->"🟪 Connections";case "krillion"->"🦐 Krillion";default->"🔗 Chainle";};}
    private static String resultText(String g, ResultSet r) throws SQLException { if("wordle".equals(g)) return r.getBoolean("is_win") ? r.getInt("guesses")+" guesses" : "Did not solve"; if("connections".equals(g)) return r.getInt("categories_solved")+" categories, "+r.getInt("mistakes")+" mistakes"; return r.getInt("score")+" points"; }
    private enum Game { WORDLE("wordle"), CONNECTIONS("connections"), KRILLION("krillion"), CHAINLE("chainle"); final String code; Game(String c){code=c;} }
}
