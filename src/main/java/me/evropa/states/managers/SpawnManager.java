package me.evropa.states.managers;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.SpawnRental;

import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class SpawnManager {

    private final EvropaStates plugin;
    private final Map<String, SpawnRental> rentals = new ConcurrentHashMap<>();
    private long spawnTreasury = 0;
    private UUID spawnLeaderId = null;
    private double exchangeRate = 1.0; // diamond ore → netherite scrap

    public SpawnManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        rentals.clear();
        spawnTreasury = 0;
        String leader = plugin.getConfig().getString("spawn.leader", null);
        try {
            spawnLeaderId = leader != null && !leader.isBlank() ? UUID.fromString(leader) : null;
        } catch (IllegalArgumentException e) {
            spawnLeaderId = null;
            plugin.getLogger().warning("Invalid spawn.leader UUID in config.yml: " + leader);
        }
        try (Connection conn = plugin.getDatabase().getConnection()) {

            ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM spawn_rentals");
            while (rs.next()) {
                if ("spawn_treasury".equals(rs.getString("id"))) {
                    spawnTreasury = rs.getLong("treasury");
                    continue;
                }
                SpawnRental r = new SpawnRental(
                    rs.getString("id"),
                    rs.getString("region_name"),
                    rs.getString("world_name"),
                    rs.getLong("weekly_price"),
                    rs.getLong("created_at")
                );
                String tenantStr = rs.getString("tenant_uuid");
                if (tenantStr != null) r.setTenantId(UUID.fromString(tenantStr));
                r.setTenantStateId(rs.getString("tenant_state_id"));
                r.setTreasury(rs.getLong("treasury"));
                r.setFreeWeeks(rs.getInt("free_weeks"));
                rentals.put(r.getId(), r);
            }

            // Load exchange rate
            ResultSet ex = conn.createStatement().executeQuery("SELECT diamond_to_netherite FROM exchange_rate WHERE id=1");
            if (ex.next()) exchangeRate = Math.max(0.0001D, ex.getDouble(1));

        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load spawn data", e);
        }
    }

    // =================== RENTALS ===================

    public SpawnRental createRental(String regionName, String worldName, long weeklyPrice) {
        String id = UUID.randomUUID().toString();
        SpawnRental r = new SpawnRental(id, regionName, worldName, weeklyPrice, System.currentTimeMillis());
        rentals.put(id, r);
        saveRental(r);
        plugin.getDatabase().log(spawnLeaderId != null ? spawnLeaderId.toString() : "system",
            "CREATE_RENTAL", id, regionName);
        return r;
    }

    public boolean rentRegion(SpawnRental rental, UUID tenantId, String tenantStateId) {
        if (rental.isOccupied()) return false;
        rental.setTenantId(tenantId);
        rental.setTenantStateId(tenantStateId);
        saveRental(rental);
        plugin.getWorldGuard().addRentalMember(rental.getRegionName(),
            rental.getWorldName(), tenantId);
        plugin.getDatabase().log(tenantId.toString(), "RENT", rental.getId(), null);
        return true;
    }

    public void evict(SpawnRental rental) {
        if (!rental.isOccupied()) return;
        UUID old = rental.getTenantId();
        plugin.getWorldGuard().removeRentalMember(rental.getRegionName(),
            rental.getWorldName(), old);
        rental.setTenantId(null);
        rental.setTenantStateId(null);
        rental.setTreasury(0);
        rental.setFreeWeeks(0);
        saveRental(rental);
        plugin.getDatabase().log("system", "EVICT", rental.getId(), old.toString());
    }

    public void deleteRental(SpawnRental rental) {
        if (rental.isOccupied()) evict(rental);
        rentals.remove(rental.getId());
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM spawn_rentals WHERE id=?")) {
            ps.setString(1, rental.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete rental", e);
        }
    }

    public void saveRental(SpawnRental r) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO spawn_rentals(id,region_name,world_name,tenant_uuid," +
                 "tenant_state_id,weekly_price,treasury,free_weeks,created_at) VALUES(?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, r.getId());
            ps.setString(2, r.getRegionName());
            ps.setString(3, r.getWorldName());
            ps.setString(4, r.getTenantId() != null ? r.getTenantId().toString() : null);
            ps.setString(5, r.getTenantStateId());
            ps.setLong(6, r.getWeeklyPrice());
            ps.setLong(7, r.getTreasury());
            ps.setInt(8, r.getFreeWeeks());
            ps.setLong(9, r.getCreatedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save rental", e);
        }
    }

    // =================== SPAWN TREASURY ===================

    public void addToSpawnTreasury(long amount) {
        spawnTreasury += amount;
        saveSpawnTreasury();
        plugin.getDatabase().log("system", "SPAWN_TREASURY_ADD", null, String.valueOf(amount));
    }

    public long getSpawnTreasury() { return spawnTreasury; }

    private void saveSpawnTreasury() {
        // Stored as a special rental with id = "spawn_treasury"
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO spawn_rentals(id,region_name,world_name,weekly_price,treasury,created_at)" +
                 " VALUES('spawn_treasury','__treasury__','world',0,?,0)")) {
            ps.setLong(1, spawnTreasury);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save spawn treasury", e);
        }
    }

    // =================== EXCHANGE RATE ===================

    public double getExchangeRate() { return exchangeRate; }

    public void setExchangeRate(double rate) {
        this.exchangeRate = rate;
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "UPDATE exchange_rate SET diamond_to_netherite=? WHERE id=1")) {
            ps.setDouble(1, rate);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save exchange rate", e);
        }
        plugin.getDatabase().log(spawnLeaderId != null ? spawnLeaderId.toString() : "system",
            "SET_EXCHANGE_RATE", null, String.valueOf(rate));
    }

    // =================== SPAWN LEADER ===================

    public UUID getSpawnLeaderId() { return spawnLeaderId; }
    public void setSpawnLeaderId(UUID id) {
        this.spawnLeaderId = id;
        plugin.getConfig().set("spawn.leader", id != null ? id.toString() : null);
        plugin.saveConfig();
    }

    public boolean isSpawnLeader(UUID uuid) {
        return uuid.equals(spawnLeaderId);
    }

    public Collection<SpawnRental> getAllRentals() {
        return rentals.values().stream()
            .filter(r -> !r.getId().equals("spawn_treasury"))
            .toList();
    }

    public SpawnRental getRental(String id) { return rentals.get(id); }
}
