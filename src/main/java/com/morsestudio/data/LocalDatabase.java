package com.morsestudio.data;

import com.morsestudio.model.Direction;
import com.morsestudio.model.TranslationRecord;
import com.morsestudio.model.UserAccount;
import com.morsestudio.model.UserRole;
import com.morsestudio.model.UserSettings;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Local-only SQLite persistence for accounts, settings, and each user's history. */
public final class LocalDatabase {
    private static final int HASH_ITERATIONS = 210_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter HISTORY_TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a");
    private final String jdbcUrl;

    public LocalDatabase() throws Exception {
        Path directory = appDataDirectory();
        Files.createDirectories(directory);
        Path databaseFile = directory.resolve("morse-studio.db");
        Class.forName("org.sqlite.JDBC");
        jdbcUrl = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
        initialize();
    }

    private Path appDataDirectory() {
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) return Path.of(appData, "MorseStudio");
        return Path.of(System.getProperty("user.home"), ".morse-studio");
    }

    private Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private void initialize() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    password_salt BLOB NOT NULL,
                    password_hash BLOB NOT NULL,
                    role TEXT NOT NULL CHECK (role IN ('ADMIN', 'USER')),
                    created_at TEXT NOT NULL
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS user_settings (
                    user_id INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
                    sound_enabled INTEGER NOT NULL DEFAULT 1,
                    light_enabled INTEGER NOT NULL DEFAULT 1,
                    speed INTEGER NOT NULL DEFAULT 2 CHECK (speed BETWEEN 1 AND 3)
                )
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS translations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    input TEXT NOT NULL,
                    output TEXT NOT NULL,
                    direction TEXT NOT NULL CHECK (direction IN ('TEXT_TO_MORSE', 'MORSE_TO_TEXT')),
                    created_at TEXT NOT NULL
                )
                """);
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_translations_user_created ON translations(user_id, id DESC)");
        }
    }

    public boolean hasUsers() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT EXISTS(SELECT 1 FROM users)")) {
            return result.next() && result.getInt(1) == 1;
        }
    }

    public UserAccount createUser(String username, char[] password, UserRole role) throws Exception {
        validateUsername(username);
        validatePassword(password);
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] hash = passwordHash(password, salt);
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO users(username, password_salt, password_hash, role, created_at) VALUES (?, ?, ?, ?, ?)")) {
                insert.setString(1, username.trim());
                insert.setBytes(2, salt);
                insert.setBytes(3, hash);
                insert.setString(4, role.name());
                insert.setString(5, Instant.now().toString());
                insert.executeUpdate();
                long id;
                try (Statement identity = connection.createStatement();
                     ResultSet result = identity.executeQuery("SELECT last_insert_rowid()")) {
                    if (!result.next()) throw new SQLException("Could not create the account");
                    id = result.getLong(1);
                }
                try (PreparedStatement settings = connection.prepareStatement(
                        "INSERT INTO user_settings(user_id, sound_enabled, light_enabled, speed) VALUES (?, 1, 1, 2)")) {
                    settings.setLong(1, id);
                    settings.executeUpdate();
                }
                connection.commit();
                return new UserAccount(id, username.trim(), role);
            } catch (Exception failure) {
                connection.rollback();
                throw failure;
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public Optional<UserAccount> authenticate(String username, char[] password) throws Exception {
        if (username == null || password == null) return Optional.empty();
        try (Connection connection = connect(); PreparedStatement query = connection.prepareStatement(
                "SELECT id, username, password_salt, password_hash, role FROM users WHERE username = ?")) {
            query.setString(1, username.trim());
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) return Optional.empty();
                byte[] salt = result.getBytes("password_salt");
                byte[] expected = result.getBytes("password_hash");
                byte[] actual = passwordHash(password, salt);
                if (!MessageDigest.isEqual(expected, actual)) return Optional.empty();
                return Optional.of(new UserAccount(result.getLong("id"), result.getString("username"),
                        UserRole.valueOf(result.getString("role"))));
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public List<UserAccount> users() throws SQLException {
        List<UserAccount> users = new ArrayList<>();
        try (Connection connection = connect(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT id, username, role FROM users ORDER BY username COLLATE NOCASE")) {
            while (result.next()) {
                users.add(new UserAccount(result.getLong("id"), result.getString("username"),
                        UserRole.valueOf(result.getString("role"))));
            }
        }
        return users;
    }

    public void deleteUser(long userId) throws SQLException {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try {
                String role;
                try (PreparedStatement query = connection.prepareStatement("SELECT role FROM users WHERE id = ?")) {
                    query.setLong(1, userId);
                    try (ResultSet result = query.executeQuery()) {
                        if (!result.next()) throw new SQLException("That account no longer exists");
                        role = result.getString(1);
                    }
                }
                if ("ADMIN".equals(role)) {
                    try (Statement count = connection.createStatement();
                         ResultSet result = count.executeQuery("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")) {
                        if (result.next() && result.getInt(1) <= 1) {
                            throw new SQLException("The last administrator account cannot be removed");
                        }
                    }
                }
                try (PreparedStatement delete = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
                    delete.setLong(1, userId);
                    delete.executeUpdate();
                }
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public UserSettings loadSettings(long userId) throws SQLException {
        try (Connection connection = connect(); PreparedStatement query = connection.prepareStatement(
                "SELECT sound_enabled, light_enabled, speed FROM user_settings WHERE user_id = ?")) {
            query.setLong(1, userId);
            try (ResultSet result = query.executeQuery()) {
                if (!result.next()) return UserSettings.defaults();
                return new UserSettings(result.getInt("sound_enabled") != 0,
                        result.getInt("light_enabled") != 0, result.getInt("speed"));
            }
        }
    }

    public void saveSettings(long userId, UserSettings settings) throws SQLException {
        try (Connection connection = connect(); PreparedStatement update = connection.prepareStatement("""
                INSERT INTO user_settings(user_id, sound_enabled, light_enabled, speed) VALUES (?, ?, ?, ?)
                ON CONFLICT(user_id) DO UPDATE SET sound_enabled = excluded.sound_enabled,
                    light_enabled = excluded.light_enabled, speed = excluded.speed
                """)) {
            update.setLong(1, userId);
            update.setInt(2, settings.soundEnabled() ? 1 : 0);
            update.setInt(3, settings.lightEnabled() ? 1 : 0);
            update.setInt(4, settings.speed());
            update.executeUpdate();
        }
    }

    public void saveTranslation(long userId, TranslationRecord record) throws SQLException {
        try (Connection connection = connect(); PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO translations(user_id, input, output, direction, created_at) VALUES (?, ?, ?, ?, ?)")) {
            insert.setLong(1, userId);
            insert.setString(2, record.input());
            insert.setString(3, record.output());
            insert.setString(4, record.direction().name());
            insert.setString(5, Instant.now().toString());
            insert.executeUpdate();
        }
    }

    public List<TranslationRecord> recentTranslations(long userId, int limit) throws SQLException {
        List<TranslationRecord> records = new ArrayList<>();
        try (Connection connection = connect(); PreparedStatement query = connection.prepareStatement("""
                SELECT input, output, direction, created_at FROM translations
                WHERE user_id = ? ORDER BY id DESC LIMIT ?
                """)) {
            query.setLong(1, userId);
            query.setInt(2, Math.max(1, Math.min(limit, 500)));
            try (ResultSet result = query.executeQuery()) {
                while (result.next()) {
                    String time = HISTORY_TIME.withZone(ZoneId.systemDefault()).format(Instant.parse(result.getString("created_at")));
                    records.add(new TranslationRecord(result.getString("input"), result.getString("output"),
                            Direction.valueOf(result.getString("direction")), time));
                }
            }
        }
        return List.copyOf(records);
    }

    public void clearTranslations(long userId) throws SQLException {
        try (Connection connection = connect(); PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM translations WHERE user_id = ?")) {
            delete.setLong(1, userId);
            delete.executeUpdate();
        }
    }

    private static void validateUsername(String username) {
        if (username == null || !username.trim().matches("[A-Za-z0-9_.-]{3,24}")) {
            throw new IllegalArgumentException("Username must be 3–24 characters: letters, numbers, dot, dash, or underscore.");
        }
    }

    private static void validatePassword(char[] password) {
        if (password == null || password.length < 8) throw new IllegalArgumentException("Password must be at least 8 characters.");
    }

    private static byte[] passwordHash(char[] password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, HASH_ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
