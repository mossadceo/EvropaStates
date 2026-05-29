package me.evropa.states.integrations;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.*;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class WorldGuardIntegration {

    private final EvropaStates plugin;

    public WorldGuardIntegration(EvropaStates plugin) {
        this.plugin = plugin;
    }

    private RegionManager getRegionManager(String worldName) {
        World world = plugin.getServer().getWorld(worldName);
        if (world == null) return null;
        return WorldGuard.getInstance().getPlatform()
            .getRegionContainer().get(BukkitAdapter.adapt(world));
    }

    public boolean createPolygonRegion(String regionId, List<double[]> points, String worldName) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return false;

        if (rm.hasRegion(regionId)) return true;

        List<BlockVector2> verts = new ArrayList<>();
        for (double[] p : points) {
            verts.add(BlockVector2.at((int) Math.round(p[0]), (int) Math.round(p[1])));
        }

        if (verts.size() < 3) return false;

        ProtectedPolygonalRegion region = new ProtectedPolygonalRegion(
            regionId, verts, -64, 320
        );
        region.setPriority(1);
        // Явно разрешаем всё — PvP, гриф и т.д.
        region.setFlag(Flags.BUILD, StateFlag.State.ALLOW);
        region.setFlag(Flags.PVP, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_BREAK, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_PLACE, StateFlag.State.ALLOW);
        region.setFlag(Flags.INTERACT, StateFlag.State.ALLOW);
        rm.addRegion(region);
        try { rm.saveChanges(); } catch (Exception e) {
            plugin.getLogger().warning("WG save error for " + regionId + ": " + e.getMessage());
        }
        return true;
    }

    public String getRegionAt(Location loc) {
        RegionManager rm = getRegionManager(loc.getWorld().getName());
        if (rm == null) return null;
        BlockVector3 point = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        ApplicableRegionSet set = rm.getApplicableRegions(point);
        for (ProtectedRegion region : set) {
            if (!region.getId().equals("__global__")) return region.getId();
        }
        return null;
    }

    public boolean isInRegion(Location loc, String regionName) {
        RegionManager rm = getRegionManager(loc.getWorld().getName());
        if (rm == null) return false;
        ProtectedRegion region = rm.getRegion(regionName);
        if (region == null) return false;
        BlockVector3 point = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        return region.contains(point);
    }

    public void updateProvinceRegion(Province province, State state) {
        RegionManager rm = getRegionManager(province.getWorldName());
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(province.getRegionName());
        if (region == null) return;

        // PvP и гриф всегда разрешены — флаги не ставим
        for (UUID uuid : state.getAllMembers()) {
            region.getMembers().addPlayer(uuid);
        }
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void resetProvinceRegion(Province province) {
        RegionManager rm = getRegionManager(province.getWorldName());
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(province.getRegionName());
        if (region == null) return;
        // Всё разрешено
        region.setFlag(Flags.BUILD, StateFlag.State.ALLOW);
        region.setFlag(Flags.PVP, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_BREAK, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_PLACE, StateFlag.State.ALLOW);
        region.setFlag(Flags.INTERACT, StateFlag.State.ALLOW);
        region.getMembers().clear();
        region.getOwners().clear();
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void createCircularRegion(String regionName, Location center, int radius, World world) {
        createCircularPolygonRegion(regionName, center, radius, world);
    }

    public void createCircularPolygonRegion(String regionName, Location center, int radius, World world) {
        RegionManager rm = getRegionManager(world.getName());
        if (rm == null) return;
        List<BlockVector2> vertices = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            double angle = (Math.PI * 2.0D * i) / 64.0D;
            int x = (int) Math.round(center.getX() + Math.cos(angle) * radius);
            int z = (int) Math.round(center.getZ() + Math.sin(angle) * radius);
            vertices.add(BlockVector2.at(x, z));
        }
        ProtectedPolygonalRegion region = new ProtectedPolygonalRegion(regionName, vertices, -64, 320);
        region.setPriority(10);
        rm.addRegion(region);
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void setSeaTerritoryFlags(String regionName, String worldName) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(regionName);
        if (region == null) return;
        region.setFlag(Flags.BUILD, StateFlag.State.ALLOW);
        region.setFlag(Flags.PVP, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_BREAK, StateFlag.State.ALLOW);
        region.setFlag(Flags.BLOCK_PLACE, StateFlag.State.ALLOW);
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void removeRegion(String regionName, String worldName) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return;
        rm.removeRegion(regionName);
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void addRentalMember(String regionName, String worldName, UUID uuid) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(regionName);
        if (region == null) return;
        region.getMembers().addPlayer(uuid);
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public void removeRentalMember(String regionName, String worldName, UUID uuid) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return;
        ProtectedRegion region = rm.getRegion(regionName);
        if (region == null) return;
        region.getMembers().removePlayer(uuid);
        try { rm.saveChanges(); } catch (Exception ignored) {}
    }

    public boolean isInsideSpawn(Location loc) {
        int size = plugin.getConfig().getInt("spawn.size", 300) / 2;
        return Math.abs(loc.getBlockX()) <= size && Math.abs(loc.getBlockZ()) <= size;
    }

    public boolean regionExists(String regionName, String worldName) {
        RegionManager rm = getRegionManager(worldName);
        return rm != null && rm.hasRegion(regionName);
    }

    /** Сбрасывает DENY-флаги у всех уже существующих регионов в мире провинций. */
    public void clearAllRegionFlags(String worldName) {
        RegionManager rm = getRegionManager(worldName);
        if (rm == null) return;
        for (ProtectedRegion region : rm.getRegions().values()) {
            if (region.getId().equals("__global__")) continue;
            region.setFlag(Flags.BUILD, StateFlag.State.ALLOW);
            region.setFlag(Flags.PVP, StateFlag.State.ALLOW);
            region.setFlag(Flags.BLOCK_BREAK, StateFlag.State.ALLOW);
            region.setFlag(Flags.BLOCK_PLACE, StateFlag.State.ALLOW);
            region.setFlag(Flags.INTERACT, StateFlag.State.ALLOW);
        }
        try { rm.saveChanges(); } catch (Exception ignored) {}
        plugin.getLogger().info("[WG] Флаги сброшены у " + rm.getRegions().size() + " регионов в " + worldName);
    }
}
