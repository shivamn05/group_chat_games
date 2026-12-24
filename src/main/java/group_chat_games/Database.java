package group_chat_games;

import java.sql.*;
import java.nio.file.Path;

public final class Database {
    private static final Path DATABASE_DIRECTORY = Path.of("databases");
    private static final Path PROFILE_DATABASE = DATABASE_DIRECTORY.resolve("profiles.db");

    private Database() {}

    public static void initialize(long chatId) {
        initializeProfiles();
        try {
            java.nio.file.Files.createDirectories(DATABASE_DIRECTORY);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not create database directory", e);
        }
        try (Connection c = DriverManager.getConnection(databaseUrl(chatId)); Statement s = c.createStatement()) {
            s.executeUpdate("PRAGMA foreign_keys = ON");
            s.executeUpdate("PRAGMA busy_timeout = 10000");
            s.executeUpdate("PRAGMA journal_mode = WAL");
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS players (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    telegram_user_id INTEGER NOT NULL UNIQUE,
                    username TEXT NOT NULL,
                    telegram_username TEXT,
                    chat_type TEXT NOT NULL DEFAULT 'group',
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    is_active INTEGER NOT NULL DEFAULT 1
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS games (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    code TEXT NOT NULL UNIQUE,
                    name TEXT NOT NULL,
                    is_active INTEGER NOT NULL DEFAULT 1
                )
                """);
            s.executeUpdate("""
                CREATE TABLE IF NOT EXISTS daily_submissions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    player_id INTEGER NOT NULL REFERENCES players(id),
                    game TEXT NOT NULL REFERENCES games(code),
                    puzzle_date TEXT NOT NULL,
                    puzzle_number INTEGER NOT NULL,
                    score INTEGER,
                    guesses INTEGER,
                    categories_solved INTEGER,
                    mistakes INTEGER,
                    is_win INTEGER,
                    submitted_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL,
                    raw_submission TEXT,
                    status TEXT NOT NULL DEFAULT 'valid',
                    UNIQUE(player_id, game, puzzle_date)
                )
                """);
            s.executeUpdate("CREATE TABLE IF NOT EXISTS weekly_game_points (id INTEGER PRIMARY KEY AUTOINCREMENT, player_id INTEGER NOT NULL REFERENCES players(id), game TEXT NOT NULL, week_start TEXT NOT NULL, points INTEGER NOT NULL, calculated_at TEXT NOT NULL, UNIQUE(player_id, game, week_start))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS weekly_rankings (id INTEGER PRIMARY KEY AUTOINCREMENT, player_id INTEGER NOT NULL REFERENCES players(id), week_start TEXT NOT NULL, total_points INTEGER NOT NULL, rank INTEGER NOT NULL, announced_at TEXT, UNIQUE(player_id, week_start))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS admin_actions (id INTEGER PRIMARY KEY AUTOINCREMENT, admin_id INTEGER NOT NULL, action_type TEXT NOT NULL, target_id INTEGER, reason TEXT, created_at TEXT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS chat_metadata (chat_id INTEGER PRIMARY KEY, chat_title TEXT NOT NULL, updated_at TEXT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS weekly_announcements (week_start TEXT PRIMARY KEY, announced_at TEXT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS active_games (game TEXT PRIMARY KEY, is_active INTEGER NOT NULL DEFAULT 1)");
            try (PreparedStatement p = c.prepareStatement("INSERT OR IGNORE INTO active_games(game,is_active) VALUES(?,1)")) {
                for (String game : Game.codes()) { p.setString(1, game); p.addBatch(); }
                p.executeBatch();
            }
            addColumnIfMissing(s, "players", "chat_type", "TEXT NOT NULL DEFAULT 'group'");
            addColumnIfMissing(s, "daily_submissions", "puzzle_number", "INTEGER NOT NULL DEFAULT 0");
            try (PreparedStatement p = c.prepareStatement("INSERT OR IGNORE INTO games(code, name) VALUES (?, ?)")) {
                String[][] games = {{"wordle", "NYT Wordle"}, {"connections", "NYT Connections"}, {"krillion", "Krillion"}, {"chainle", "Chainle"}};
                for (String[] game : games) { p.setString(1, game[0]); p.setString(2, game[1]); p.addBatch(); }
                p.executeBatch();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not initialize database", e);
        }
    }

    private static void initializeProfiles() {
        try { java.nio.file.Files.createDirectories(DATABASE_DIRECTORY); }
        catch (java.io.IOException e) { throw new IllegalStateException("Could not create database directory", e); }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS profiles (telegram_user_id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, created_at TEXT NOT NULL, updated_at TEXT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS submissions (id INTEGER PRIMARY KEY AUTOINCREMENT, telegram_user_id INTEGER NOT NULL, game TEXT NOT NULL, puzzle_date TEXT NOT NULL, puzzle_number INTEGER NOT NULL, score INTEGER, guesses INTEGER, categories_solved INTEGER, mistakes INTEGER, is_win INTEGER NOT NULL, submitted_at TEXT NOT NULL, updated_at TEXT NOT NULL, raw_submission TEXT, status TEXT NOT NULL DEFAULT 'valid', UNIQUE(telegram_user_id, game, puzzle_date))");
        } catch (SQLException e) { throw new IllegalStateException("Could not initialize profile database", e); }
    }

    private static void addColumnIfMissing(Statement s, String table, String column, String definition) throws SQLException {
        try { s.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition); }
        catch (SQLException e) { if (!e.getMessage().toLowerCase().contains("duplicate column")) throw e; }
    }

    private static String databaseUrl(long chatId) {
        // Telegram chat IDs are numeric; String.valueOf prevents path injection.
        return "jdbc:sqlite:" + DATABASE_DIRECTORY.resolve("chat_" + chatId + ".db");
    }

    public static void deleteChatDatabase(long chatId) {
        try {
            java.nio.file.Files.deleteIfExists(DATABASE_DIRECTORY.resolve("chat_" + chatId + ".db"));
            java.nio.file.Files.deleteIfExists(DATABASE_DIRECTORY.resolve("chat_" + chatId + ".db-wal"));
            java.nio.file.Files.deleteIfExists(DATABASE_DIRECTORY.resolve("chat_" + chatId + ".db-shm"));
            initializedChats.remove(chatId);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not delete removed chat database", e);
        }
    }

    public static Connection connect(long chatId) throws SQLException {
        initializeIfNeeded(chatId);
        Connection connection = DriverManager.getConnection(databaseUrl(chatId));
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 10000");
            statement.execute("PRAGMA journal_mode = WAL");
        }
        return connection;
    }

    private static final java.util.Set<Long> initializedChats = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void initializeIfNeeded(long chatId) {
        if (!initializedChats.contains(chatId)) {
            initialize(chatId);
            initializedChats.add(chatId);
        }
    }

    public static boolean hasPlayer(long chatId, long telegramId) {
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("SELECT 1 FROM players WHERE telegram_user_id = ?")) {
            p.setLong(1, telegramId);
            return p.executeQuery().next();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static void updatePlayerChatType(long chatId, long telegramId, String chatType) {
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("UPDATE players SET chat_type=?, updated_at=? WHERE telegram_user_id=?")) {
            p.setString(1, chatType); p.setString(2, BusinessTime.nowUtc().toString()); p.setLong(3, telegramId); p.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static void saveChatTitle(long chatId, String title) {
        if (title == null || title.isBlank()) return;
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("INSERT INTO chat_metadata(chat_id, chat_title, updated_at) VALUES(?,?,?) ON CONFLICT(chat_id) DO UPDATE SET chat_title=excluded.chat_title, updated_at=excluded.updated_at")) {
            p.setLong(1, chatId); p.setString(2, title); p.setString(3, BusinessTime.nowUtc().toString()); p.executeUpdate();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static String chatTitle(long chatId) {
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("SELECT chat_title FROM chat_metadata WHERE chat_id=?")) {
            p.setLong(1, chatId); try (ResultSet r = p.executeQuery()) { return r.next() ? r.getString(1) : "Group " + chatId; }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static java.util.List<Long> allGroupChats() {
        java.util.List<Long> result = new java.util.ArrayList<>();
        try (var paths = java.nio.file.Files.list(DATABASE_DIRECTORY)) {
            paths.filter(p -> p.getFileName().toString().startsWith("chat_") && p.toString().endsWith(".db")).forEach(path -> {
                try {
                    long chatId = Long.parseLong(path.getFileName().toString().replace("chat_", "").replace(".db", ""));
                    try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("SELECT 1 FROM players WHERE chat_type IN ('group','supergroup') LIMIT 1")) {
                        if (p.executeQuery().next()) result.add(chatId);
                    }
                } catch (Exception ignored) { }
            });
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        return result;
    }

    public static boolean claimWeeklyAnnouncement(long chatId, java.time.LocalDate weekStart) {
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("INSERT OR IGNORE INTO weekly_announcements(week_start, announced_at) VALUES(?,?)")) {
            p.setString(1, weekStart.toString()); p.setString(2, BusinessTime.nowUtc().toString()); return p.executeUpdate() == 1;
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static java.util.Map<String, Boolean> activeGames(long chatId) {
        java.util.Map<String, Boolean> games = new java.util.LinkedHashMap<>();
        String sql = "SELECT game,is_active FROM active_games ORDER BY CASE game "
                + "WHEN 'wordle' THEN 1 WHEN 'connections' THEN 2 "
                + "WHEN 'krillion' THEN 3 ELSE 4 END";
        try (Connection connection = connect(chatId);
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet results = statement.executeQuery()) {
            while (results.next()) games.put(results.getString(1), results.getBoolean(2));
            return games;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void setGameActive(long chatId, String game, boolean active) {
        if (!Game.isKnown(game)) {
            throw new IllegalArgumentException("Unknown game: " + game);
        }
        if (!activeGames(chatId).containsKey(game)) {
            throw new IllegalArgumentException("Game not found: " + game);
        }
        if (!active && activeGames(chatId).entrySet().stream().filter(java.util.Map.Entry::getValue).count() <= 1) {
            throw new IllegalArgumentException("At least one game must remain active in this group.");
        }
        try (Connection connection = connect(chatId);
             PreparedStatement statement = connection.prepareStatement("UPDATE active_games SET is_active=? WHERE game=?")) {
            statement.setBoolean(1, active);
            statement.setString(2, game);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean hasGlobalProfile(long telegramId) {
        initializeProfiles();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); PreparedStatement p = c.prepareStatement("SELECT 1 FROM profiles WHERE telegram_user_id=?")) {
            p.setLong(1, telegramId); return p.executeQuery().next();
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public static String globalName(long telegramId) {
        initializeProfiles();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); PreparedStatement p = c.prepareStatement("SELECT username FROM profiles WHERE telegram_user_id=?")) {
            p.setLong(1, telegramId); try (ResultSet r=p.executeQuery()) { return r.next() ? r.getString(1) : null; }
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    private static void createGlobalProfile(long telegramId, String name) {
        initializeProfiles();
        String now = BusinessTime.nowUtc().toString();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); PreparedStatement p = c.prepareStatement("INSERT INTO profiles(telegram_user_id,username,created_at,updated_at) VALUES(?,?,?,?)")) {
            p.setLong(1, telegramId); p.setString(2, name); p.setString(3, now); p.setString(4, now); p.executeUpdate();
        } catch (SQLException e) {
            if (e.getMessage().contains("UNIQUE")) {
                throw new IllegalArgumentException("That leaderboard name is already in use.");
            }
            throw new IllegalStateException(e);
        }
    }

    public static void createPlayer(long chatId, long id, String name, String telegramUsername) {
        createPlayer(chatId, id, name, telegramUsername, "group");
    }

    public static void createPlayer(long chatId, long id, String name, String telegramUsername, String chatType) {
        name = normalizeName(name);
        if (!hasGlobalProfile(id)) createGlobalProfile(id, name);
        name = globalName(id);
        String now = BusinessTime.nowUtc().toString();
        try (Connection c = connect(chatId); PreparedStatement existing = c.prepareStatement("SELECT 1 FROM players WHERE lower(username) = lower(?)")) {
            existing.setString(1, name);
            if (existing.executeQuery().next()) throw new IllegalArgumentException("That leaderboard name is already in use in this chat.");
        } catch (SQLException e) { throw new IllegalStateException(e); }
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("INSERT INTO players(telegram_user_id, username, telegram_username, chat_type, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)")) {
            p.setLong(1, id); p.setString(2, name); p.setString(3, telegramUsername); p.setString(4, chatType); p.setString(5, now); p.setString(6, now); p.executeUpdate();
        } catch (SQLException e) { if (e.getMessage().contains("UNIQUE")) throw new IllegalArgumentException("You are already registered in this chat."); throw new IllegalStateException(e); }
        if ("group".equals(chatType) || "supergroup".equals(chatType)) backfillSubmissions(chatId, id);
    }

    public static void updatePlayerName(long chatId, long id, String name) {
        name = normalizeName(name);
        initializeProfiles();
        String now = BusinessTime.nowUtc().toString();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); PreparedStatement p = c.prepareStatement("UPDATE profiles SET username=?, updated_at=? WHERE telegram_user_id=?")) {
            p.setString(1, name); p.setString(2, now); p.setLong(3, id);
            if (p.executeUpdate() == 0) throw new IllegalArgumentException("You are not registered yet.");
        } catch (SQLException e) { if (e.getMessage().contains("UNIQUE")) throw new IllegalArgumentException("That leaderboard name is already in use."); throw new IllegalStateException(e); }
        syncNameToGroups(id, name);
    }

    private static void syncNameToGroups(long telegramId, String name) {
        for (long groupChat : groupChatsForPlayer(telegramId)) {
            try (Connection c=connect(groupChat); PreparedStatement p=c.prepareStatement("UPDATE players SET username=?, updated_at=? WHERE telegram_user_id=?")) {
                p.setString(1,name); p.setString(2,BusinessTime.nowUtc().toString()); p.setLong(3,telegramId); p.executeUpdate();
            } catch (SQLException e) { throw new IllegalStateException(e); }
        }
    }

    public static void saveGlobalSubmission(long telegramId, GameSubmission sub) {
        initializeProfiles();
        String now = BusinessTime.nowUtc().toString();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE); PreparedStatement p = c.prepareStatement("INSERT INTO submissions(telegram_user_id,game,puzzle_date,puzzle_number,score,guesses,categories_solved,mistakes,is_win,submitted_at,updated_at,raw_submission) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")) {
            p.setLong(1, telegramId); p.setString(2, sub.game()); p.setString(3, sub.puzzleDate().toString()); p.setInt(4, sub.puzzleNumber());
            setNullableInt(p, 5, sub.score()); setNullableInt(p, 6, sub.guesses()); setNullableInt(p, 7, sub.categoriesSolved()); setNullableInt(p, 8, sub.mistakes());
            p.setBoolean(9, sub.win()); p.setString(10, now); p.setString(11, now); p.setString(12, sub.rawText()); p.executeUpdate();
        } catch (SQLException e) { if (e.getMessage().contains("UNIQUE")) throw new IllegalArgumentException("You already submitted this game today."); throw new IllegalStateException(e); }
    }

    private static void setNullableInt(PreparedStatement statement, int index, Integer value) throws SQLException {
        if (value == null) statement.setNull(index, Types.INTEGER);
        else statement.setInt(index, value);
    }

    /** Copies existing results into a group joined after the user submitted them elsewhere. */
    private static void backfillSubmissions(long targetChatId, long telegramId) {
        initializeProfiles();
        try (Connection source = DriverManager.getConnection("jdbc:sqlite:" + PROFILE_DATABASE);
             PreparedStatement read = source.prepareStatement("SELECT game,puzzle_date,puzzle_number,score,guesses,categories_solved,mistakes,is_win,submitted_at,updated_at,raw_submission,status FROM submissions WHERE telegram_user_id=?")) {
            read.setLong(1, telegramId);
            try (ResultSet rows = read.executeQuery(); Connection target = connect(targetChatId);
                     PreparedStatement player = target.prepareStatement("SELECT id FROM players WHERE telegram_user_id=?");
                     PreparedStatement insert = target.prepareStatement("INSERT OR IGNORE INTO daily_submissions(player_id,game,puzzle_date,puzzle_number,score,guesses,categories_solved,mistakes,is_win,submitted_at,updated_at,raw_submission,status) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                    player.setLong(1, telegramId);
                    long targetPlayerId;
                    try (ResultSet p = player.executeQuery()) { if (!p.next()) return; targetPlayerId = p.getLong(1); }
                    while (rows.next()) {
                        insert.setLong(1, targetPlayerId); insert.setString(2, rows.getString("game")); insert.setString(3, rows.getString("puzzle_date")); insert.setInt(4, rows.getInt("puzzle_number"));
                        copyNullableInt(rows, insert, 5, "score"); copyNullableInt(rows, insert, 6, "guesses"); copyNullableInt(rows, insert, 7, "categories_solved"); copyNullableInt(rows, insert, 8, "mistakes");
                        insert.setBoolean(9, rows.getBoolean("is_win")); insert.setString(10, rows.getString("submitted_at")); insert.setString(11, rows.getString("updated_at")); insert.setString(12, rows.getString("raw_submission")); insert.setString(13, rows.getString("status")); insert.addBatch();
                    }
                    insert.executeBatch();
                }
        } catch (SQLException e) { throw new IllegalStateException("Could not backfill group submissions", e); }
    }

    private static void copyNullableInt(ResultSet source, PreparedStatement target, int index, String column) throws SQLException {
        Integer value = (Integer) source.getObject(column);
        if (value == null) target.setNull(index, Types.INTEGER); else target.setInt(index, value);
    }

    private static String normalizeName(String name) {
        String clean = name == null ? "" : name.trim().replaceAll("[\\r\\n\\t]", " ");
        if (clean.isBlank() || clean.length() > 32) throw new IllegalArgumentException("Choose a name between 1 and 32 characters.");
        return clean;
    }

    public static void saveSubmission(long chatId, long telegramId, GameSubmission sub) {
        String now = BusinessTime.nowUtc().toString();
        String sql = "INSERT INTO daily_submissions(player_id, game, puzzle_date, puzzle_number, score, guesses, categories_solved, mistakes, is_win, submitted_at, updated_at, raw_submission) " +
                "SELECT id, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ? FROM players WHERE telegram_user_id = ?";
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, sub.game()); p.setString(2, sub.puzzleDate().toString()); p.setInt(3, sub.puzzleNumber());
            if (sub.score() == null) p.setNull(4, Types.INTEGER); else p.setInt(4, sub.score());
            if (sub.guesses() == null) p.setNull(5, Types.INTEGER); else p.setInt(5, sub.guesses());
            if (sub.categoriesSolved() == null) p.setNull(6, Types.INTEGER); else p.setInt(6, sub.categoriesSolved());
            if (sub.mistakes() == null) p.setNull(7, Types.INTEGER); else p.setInt(7, sub.mistakes());
            p.setBoolean(8, sub.win()); p.setString(9, now); p.setString(10, now); p.setString(11, sub.rawText()); p.setLong(12, telegramId);
            if (p.executeUpdate() == 0) throw new IllegalStateException("You are not registered in this chat.");
        } catch (SQLException e) {
            if (e.getMessage().contains("UNIQUE")) throw new IllegalArgumentException("You already submitted this game today.");
            throw new IllegalStateException(e);
        }
    }

    public static java.util.List<Long> groupChatsForPlayer(long telegramId) {
        java.util.List<Long> result = new java.util.ArrayList<>();
        try (var paths = java.nio.file.Files.list(DATABASE_DIRECTORY)) {
            paths.filter(p -> p.getFileName().toString().startsWith("chat_") && p.toString().endsWith(".db")).forEach(path -> {
                try {
                    long chatId = Long.parseLong(path.getFileName().toString().replace("chat_", "").replace(".db", ""));
                    try (Connection c = DriverManager.getConnection(databaseUrl(chatId)); PreparedStatement p = c.prepareStatement("SELECT 1 FROM players WHERE telegram_user_id = ? AND chat_type IN ('group', 'supergroup')")) {
                        p.setLong(1, telegramId); if (p.executeQuery().next()) result.add(chatId);
                    }
                } catch (Exception ignored) { }
            });
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        return result;
    }

    public static String personalResults(long chatId, long telegramId) {
        StringBuilder result = new StringBuilder("📝 Your recent results\n");
        try (Connection c = connect(chatId); PreparedStatement p = c.prepareStatement("SELECT game, puzzle_date, score, guesses, categories_solved, mistakes, is_win FROM daily_submissions d JOIN players pl ON pl.id=d.player_id WHERE pl.telegram_user_id=? AND d.status='valid' ORDER BY puzzle_date DESC, submitted_at DESC LIMIT 20")) {
            p.setLong(1, telegramId);
            try (ResultSet rs = p.executeQuery()) {
                int count = 0;
                while (rs.next()) {
                    count++;
                    String game = rs.getString("game");
                    result.append(rs.getString("puzzle_date")).append(" — ").append(game).append(": ");
                    if ("wordle".equals(game)) result.append(rs.getBoolean("is_win") ? rs.getInt("guesses") + " guesses" : "did not solve");
                    else if ("connections".equals(game)) result.append(rs.getInt("categories_solved")).append(" categories, ").append(rs.getInt("mistakes")).append(" mistakes");
                    else result.append(rs.getInt("score")).append(" points");
                    result.append("\n");
                }
                if (count == 0) result.append("No results yet.");
            }
        } catch (SQLException e) { throw new IllegalStateException(e); }
        return result.toString();
    }
}
