package me.evropa.states.models;

import me.evropa.states.EvropaStates;
import me.evropa.states.managers.StateManager;

import java.util.UUID;

public class Province {

    public enum Type {
        NEUTRAL,       // PvP & grief allowed
        STATE,         // owned by a state
        SEA,           // always neutral, cannot be claimed
        SPAWN          // special spawn territory
    }

    private final String id;
    private String name;
    private String worldName;
    private String regionName;        // WorldGuard region name
    private Type type;
    private String stateId;           // null if neutral/sea/spawn
    private UUID mayorId;             // null if no mayor
    private long treasury;            // stored in diamond ore units * 100 for precision
    private long createdAt;
    private long taxDue;

    // Coordinates for map display (center point)
    private double centerX;
    private double centerZ;

    public Province(String id, String name, String worldName, String regionName,
                    Type type, double centerX, double centerZ, long createdAt) {
        this.id = id;
        this.name = name;
        this.worldName = worldName;
        this.regionName = regionName;
        this.type = type;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.createdAt = createdAt;
        this.treasury = 0;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getWorldName() { return worldName; }
    public String getRegionName() { return regionName; }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getStateId() { return stateId; }
    public void setStateId(String stateId) { this.stateId = stateId; }
    public UUID getMayorId() { return mayorId; }
    public void setMayorId(UUID mayorId) { this.mayorId = mayorId; }
    public long getTreasury() { return treasury; }
    public void setTreasury(long treasury) { this.treasury = treasury; }
    public void addToTreasury(long amount) { this.treasury += amount; }
    public boolean takeTreasury(long amount) {
        if (treasury >= amount) { treasury -= amount; return true; }
        return false;
    }
    public long getCreatedAt() { return createdAt; }
    public long getTaxDue() { return taxDue; }
    public void setTaxDue(long taxDue) { this.taxDue = taxDue; }
    public double getCenterX() { return centerX; }
    public double getCenterZ() { return centerZ; }

    public boolean hasMayor() { return mayorId != null; }

    /**
     * Weekly tax cost in diamond ore units.
     */
    public int getWeeklyTax(EvropaStates plugin) {
        if (type == Type.SEA && plugin != null) {
            var seaTerritory = plugin.getSeaTerritoryManager().getTerritoryByRegion(regionName);
            if (seaTerritory != null) return seaTerritory.getWeeklyTax(plugin);
            return plugin.getConfig().getInt("taxes.sea-territory", 15);
        }
        int baseTax;
        if (hasMayor()) {
            baseTax = plugin.getConfig().getInt("taxes.province-with-mayor", 10);
        } else {
            baseTax = plugin.getConfig().getInt("taxes.province-no-mayor", 20);
        }
        if (plugin != null && plugin.getProvinceManager().isColony(this)) {
            return baseTax * 2;
        }
        return baseTax;
    }

    public boolean isOwned() { return stateId != null; }

    public boolean isCapital(StateManager sm) {
        if (stateId == null) return false;
        State state = sm.getState(stateId);
        return state != null && id.equals(state.getCapitalProvinceId());
    }
}
