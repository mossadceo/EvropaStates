package me.evropa.states.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import me.evropa.states.EvropaStates;

import java.io.File;
import java.sql.*;
import java.util.logging.Level;

public class Database {

    private final EvropaStates plugin;
    private HikariDataSource dataSource;

    public Database(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void initialize() {
        String type = plugin.getConfig().getString("database.type", "sqlite");
        HikariConfig config = new HikariConfig();

        if (type.equalsIgnoreCase("mysql")) {
            String host = plugin.getConfig().getString("database.host", "localhost");
            int port = plugin.getConfig().getInt("database.port", 3306);
            String name = plugin.getConfig().getString("database.name", "evropastates");
            String user = plugin.getConfig().getString("database.user", "root");
            String pass = plugin.getConfig().getString("database.password", "");
            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + name + "?useSSL=false&allowPublicKeyRetrieval=true");
            config.setUsername(user);
            config.setPassword(pass);
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        } else {
            File dbFile = new File(plugin.getDataFolder(),
                    plugin.getConfig().getString("database.file", "evropastates.db"));
            plugin.getDataFolder().mkdirs();
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
            config.setMaximumPoolSize(1);
        }

        config.setPoolName("EvropaStates");
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");

        dataSource = new HikariDataSource(config);
        createTables();
    }

    private void createTables() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {

            // States
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS states (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    color TEXT NOT NULL,
                    color_hex TEXT NOT NULL,
                    leader UUID NOT NULL,
                    motd TEXT DEFAULT '',
                    capital_province_id TEXT,
                    created_at BIGINT NOT NULL,
                    last_capital_transfer BIGINT DEFAULT 0,
                    mayors_can_set_motd INTEGER DEFAULT 0,
                    mayors_can_invite_kick INTEGER DEFAULT 0,
                    mayors_can_rename INTEGER DEFAULT 0,
                    mayors_can_view_treasury INTEGER DEFAULT 0,
                    mayors_can_set_banner INTEGER DEFAULT 0,
                    mayors_can_claim INTEGER DEFAULT 0,
                    mayors_can_delete INTEGER DEFAULT 0,
                    show_treasury_on_map INTEGER DEFAULT 0,
                    treasury_diamond_ore BIGINT DEFAULT 0,
                    treasury_netherite_scrap BIGINT DEFAULT 0,
                    banner_item TEXT
                )
            """);
            // Миграция: добавляем колонки если их нет (для старых БД)
            try { stmt.execute("ALTER TABLE states ADD COLUMN treasury_diamond_ore BIGINT DEFAULT 0"); } catch (Exception ignored) {}
            try { stmt.execute("ALTER TABLE states ADD COLUMN treasury_netherite_scrap BIGINT DEFAULT 0"); } catch (Exception ignored) {}
            try { stmt.execute("ALTER TABLE states ADD COLUMN banner_item TEXT"); } catch (Exception ignored) {}

            // State members
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS state_members (
                    state_id TEXT NOT NULL,
                    player_uuid TEXT NOT NULL,
                    role TEXT NOT NULL,
                    PRIMARY KEY (state_id, player_uuid)
                )
            """);

            // Provinces
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS provinces (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    world_name TEXT NOT NULL,
                    region_name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    state_id TEXT,
                    mayor_uuid TEXT,
                    treasury BIGINT DEFAULT 0,
                    center_x REAL DEFAULT 0,
                    center_z REAL DEFAULT 0,
                    created_at BIGINT NOT NULL,
                    tax_due BIGINT DEFAULT 0
                )
            """);

            // Sea territories
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sea_territories (
                    id TEXT PRIMARY KEY,
                    state_id TEXT NOT NULL,
                    world_name TEXT NOT NULL,
                    region_name TEXT NOT NULL,
                    center_x REAL NOT NULL,
                    center_z REAL NOT NULL,
                    radius INTEGER DEFAULT 50,
                    weekly_tax INTEGER DEFAULT 15,
                    treasury BIGINT DEFAULT 0,
                    created_at BIGINT NOT NULL
                )
            """);
            try { stmt.execute("ALTER TABLE sea_territories ADD COLUMN weekly_tax INTEGER DEFAULT 15"); } catch (Exception ignored) {}

            // Spawn rentals
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS spawn_rentals (
                    id TEXT PRIMARY KEY,
                    region_name TEXT NOT NULL,
                    world_name TEXT NOT NULL,
                    tenant_uuid TEXT,
                    tenant_state_id TEXT,
                    weekly_price BIGINT NOT NULL,
                    treasury BIGINT DEFAULT 0,
                    free_weeks INTEGER DEFAULT 0,
                    created_at BIGINT NOT NULL
                )
            """);

            // Market items
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS market_items (
                    id TEXT PRIMARY KEY,
                    display_name TEXT NOT NULL,
                    material TEXT NOT NULL,
                    category TEXT NOT NULL,
                    min_price REAL NOT NULL
                )
            """);

            // Exchange rate
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS exchange_rate (
                    id INTEGER PRIMARY KEY DEFAULT 1,
                    diamond_to_netherite REAL DEFAULT 1.0
                )
            """);
            stmt.execute("INSERT OR IGNORE INTO exchange_rate(id, diamond_to_netherite) VALUES(1, 1.0)");

            // Audit log
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS audit_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    timestamp BIGINT NOT NULL,
                    actor_uuid TEXT,
                    action TEXT NOT NULL,
                    target_id TEXT,
                    details TEXT
                )
            """);

            // Player settings
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS player_settings (
                    player_uuid TEXT PRIMARY KEY,
                    territory_notifications INTEGER DEFAULT 1,
                    pending_invite_state_id TEXT
                )
            """);

        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to create database tables", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    public void log(String actorUuid, String action, String targetId, String details) {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO audit_log(timestamp, actor_uuid, action, target_id, details) VALUES(?,?,?,?,?)")) {
                ps.setLong(1, System.currentTimeMillis());
                ps.setString(2, actorUuid);
                ps.setString(3, action);
                ps.setString(4, targetId);
                ps.setString(5, details);
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Failed to write audit log", e);
            }
        });
    }
}
