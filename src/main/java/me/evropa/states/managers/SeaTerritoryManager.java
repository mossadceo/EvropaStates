package me.evropa.states.managers;

import me.evropa.states.utils.CurrencyUtil;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.SeaTerritory;
import me.evropa.states.models.State;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class SeaTerritoryManager {

    public static final int MIN_DISTANCE_FROM_ORDINARY_PROVINCE = 70;

    private final EvropaStates plugin;
    private final Map<String, SeaTerritory> territories = new ConcurrentHashMap<>();

    public enum Tier {
        SMALL(25, 15, 5),
        MEDIUM(40, 25, 10),
        LARGE(60, 40, 15);

        private final int radius;
        private final int cost;
        private final int weeklyTax;

        Tier(int radius, int cost, int weeklyTax) {
            this.radius = radius;
            this.cost = cost;
            this.weeklyTax = weeklyTax;
        }

        public int radius() { return radius; }
        public int cost() { return cost; }
        public int weeklyTax() { return weeklyTax; }
    }

    public SeaTerritoryManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        territories.clear();
        List<SeaTerritory> loadedTerritories = new ArrayList<>();
        try (Connection conn = plugin.getDatabase().getConnection();
             ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM sea_territories")) {
            while (rs.next()) {
                SeaTerritory st = new SeaTerritory(
                    rs.getString("id"),
                    rs.getString("state_id"),
                    rs.getString("world_name"),
                    rs.getString("region_name"),
                    rs.getDouble("center_x"),
                    rs.getDouble("center_z"),
                    rs.getInt("radius"),
                    rs.getInt("weekly_tax"),
                    rs.getLong("created_at")
                );
                st.setTreasury(rs.getLong("treasury"));
                territories.put(st.getId(), st);
                loadedTerritories.add(st);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load sea territories", e);
        }
        registerLoadedSeaProvinces(loadedTerritories);
    }

    private void registerLoadedSeaProvinces(List<SeaTerritory> loadedTerritories) {
        for (SeaTerritory territory : loadedTerritories) {
            State state = plugin.getStateManager().getState(territory.getStateId());
            plugin.getProvinceManager().registerSeaProvince(territory, state);
        }
    }

    public String validateBannerLocation(Block bannerBlock, Tier tier) {
        Location loc = bannerBlock.getLocation();
        if (isNearOrdinaryProvince(loc, MIN_DISTANCE_FROM_ORDINARY_PROVINCE)) {
            return "§cНельзя создать морскую территорию так близко к обычной провинции. Отойдите минимум на 70 блоков от её границы.";
        }
        if (intersectsExistingTerritory(loc.getX(), loc.getZ(), tier.radius())) {
            return "§cНельзя создать морскую территорию: она пересекается с уже существующей морской территорией.";
        }
        return null;
    }

    public boolean createTerritoryFromBanner(Player player, Block bannerBlock, Tier tier) {
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) return false;
        if (!state.isPrivileged(player.getUniqueId())) {
            player.sendMessage("§cТолько глава и заместители государства могут создавать морские территории.");
            return false;
        }

        String validationError = validateBannerLocation(bannerBlock, tier);
        if (validationError != null) {
            player.sendMessage(validationError);
            return false;
        }

        if (!CurrencyUtil.takeDiamondOre(player, tier.cost())) {
            player.sendMessage("§cНедостаточно алмазной руды. Нужно §e" + tier.cost() + "§c.");
            return false;
        }

        String regionName = "sea_" + state.getId() + "_" + System.currentTimeMillis();
        String id = UUID.randomUUID().toString();
        Location loc = bannerBlock.getLocation();

        SeaTerritory st = new SeaTerritory(id, state.getId(),
            loc.getWorld().getName(), regionName,
            loc.getX(), loc.getZ(), tier.radius(), tier.weeklyTax(), System.currentTimeMillis());

        plugin.getWorldGuard().createCircularPolygonRegion(regionName, loc, tier.radius(), loc.getWorld());
        plugin.getWorldGuard().setSeaTerritoryFlags(regionName, loc.getWorld().getName());

        territories.put(id, st);
        plugin.getProvinceManager().registerSeaProvince(st, state);
        saveTerritory(st);

        plugin.getBlueMap().addSeaTerritory(st, state);
        plugin.getDatabase().log(player.getUniqueId().toString(), "CREATE_SEA_TERRITORY",
            id, state.getId());

        player.sendMessage("§aМорская территория создана! Списано §e" + tier.cost() + " §aалмазной руды.");
        return true;
    }

    public void deleteTerritory(SeaTerritory st) {
        plugin.getWorldGuard().removeRegion(st.getRegionName(), st.getWorldName());
        plugin.getBlueMap().removeSeaTerritory(st);
        territories.remove(st.getId());
        plugin.getProvinceManager().deleteSeaProvince(st.getRegionName());
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM sea_territories WHERE id=?")) {
            ps.setString(1, st.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete sea territory", e);
        }
        plugin.getDatabase().log("system", "DELETE_SEA_TERRITORY", st.getId(), null);
    }

    public void deleteTerritoryByRegion(String regionName) {
        SeaTerritory territory = getTerritoryByRegion(regionName);
        if (territory != null) deleteTerritory(territory);
    }

    public void deleteAllOf(String stateId) {
        getTerritoriesOf(stateId).forEach(this::deleteTerritory);
    }

    public void saveTerritory(SeaTerritory st) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO sea_territories(id,state_id,world_name,region_name," +
                 "center_x,center_z,radius,weekly_tax,treasury,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, st.getId());
            ps.setString(2, st.getStateId());
            ps.setString(3, st.getWorldName());
            ps.setString(4, st.getRegionName());
            ps.setDouble(5, st.getCenterX());
            ps.setDouble(6, st.getCenterZ());
            ps.setInt(7, st.getRadius());
            ps.setInt(8, st.getWeeklyTaxValue());
            ps.setLong(9, st.getTreasury());
            ps.setLong(10, st.getCreatedAt());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save sea territory", e);
        }
    }

    public List<SeaTerritory> getTerritoriesOf(String stateId) {
        return territories.values().stream()
            .filter(t -> stateId.equals(t.getStateId()))
            .collect(Collectors.toList());
    }

    public int getCountOf(String stateId) {
        return (int) territories.values().stream()
            .filter(t -> stateId.equals(t.getStateId())).count();
    }

    public Collection<SeaTerritory> getAllTerritories() { return territories.values(); }

    public SeaTerritory getTerritoryByRegion(String regionName) {
        return territories.values().stream()
            .filter(t -> t.getRegionName().equals(regionName))
            .findFirst()
            .orElse(null);
    }

    private boolean isNearOrdinaryProvince(Location loc, double maxDistance) {
        return plugin.getProvinceManager().getAllProvinces().stream()
            .filter(p -> isOrdinaryProvinceType(p.getType()))
            .anyMatch(p -> plugin.getProvinceManager().getPolygonPoints(p.getRegionName())
                .map(points -> isPointInsideOrNearPolygon(loc.getX(), loc.getZ(), points, maxDistance))
                .orElse(false));
    }

    private boolean intersectsExistingTerritory(double x, double z, int radius) {
        return territories.values().stream().anyMatch(t -> intersects(t, x, z, radius));
    }

    public static boolean isOrdinaryProvinceType(Province.Type type) {
        return type == Province.Type.NEUTRAL || type == Province.Type.STATE;
    }

    public static boolean intersects(SeaTerritory territory, double x, double z, int radius) {
        double dx = territory.getCenterX() - x;
        double dz = territory.getCenterZ() - z;
        double minDistance = territory.getRadius() + radius;
        return dx * dx + dz * dz <= minDistance * minDistance;
    }

    public static boolean isPointInsideOrNearPolygon(double px, double pz, List<double[]> polygon, double maxDistance) {
        if (isPointInPolygon(px, pz, polygon)) return true;
        double minSquared = maxDistance * maxDistance;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
            double[] a = polygon.get(j);
            double[] b = polygon.get(i);
            if (distanceSquaredToSegment(px, pz, a[0], a[1], b[0], b[1]) <= minSquared) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPointInPolygon(double px, double pz, List<double[]> polygon) {
        boolean inside = false;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
            double xi = polygon.get(i)[0], zi = polygon.get(i)[1];
            double xj = polygon.get(j)[0], zj = polygon.get(j)[1];
            if ((zi > pz) != (zj > pz)
                && px < (xj - xi) * (pz - zi) / (zj - zi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static double distanceSquaredToSegment(
        double px, double pz, double ax, double az, double bx, double bz
    ) {
        double dx = bx - ax;
        double dz = bz - az;
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared == 0) {
            double x = px - ax;
            double z = pz - az;
            return x * x + z * z;
        }
        double t = ((px - ax) * dx + (pz - az) * dz) / lengthSquared;
        t = Math.max(0, Math.min(1, t));
        double closestX = ax + t * dx;
        double closestZ = az + t * dz;
        double x = px - closestX;
        double z = pz - closestZ;
        return x * x + z * z;
    }
}
