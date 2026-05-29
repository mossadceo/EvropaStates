package me.evropa.states.models;

import me.evropa.states.EvropaStates;

public class SeaTerritory {

    private final String id;
    private String stateId;
    private String worldName;
    private String regionName;
    private double centerX;
    private double centerZ;
    private int radius;
    private int weeklyTax;
    private long treasury;
    private long createdAt;

    public SeaTerritory(String id, String stateId, String worldName, String regionName,
                        double centerX, double centerZ, int radius, long createdAt) {
        this(id, stateId, worldName, regionName, centerX, centerZ, radius, 15, createdAt);
    }

    public SeaTerritory(String id, String stateId, String worldName, String regionName,
                        double centerX, double centerZ, int radius, int weeklyTax, long createdAt) {
        this.id = id;
        this.stateId = stateId;
        this.worldName = worldName;
        this.regionName = regionName;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.radius = radius;
        this.weeklyTax = weeklyTax;
        this.createdAt = createdAt;
        this.treasury = 0;
    }

    public String getId() { return id; }
    public String getStateId() { return stateId; }
    public String getWorldName() { return worldName; }
    public String getRegionName() { return regionName; }
    public double getCenterX() { return centerX; }
    public double getCenterZ() { return centerZ; }
    public int getRadius() { return radius; }
    public int getWeeklyTaxValue() { return weeklyTax; }
    public void setWeeklyTax(int weeklyTax) { this.weeklyTax = weeklyTax; }
    public long getTreasury() { return treasury; }
    public void setTreasury(long treasury) { this.treasury = treasury; }
    public void addToTreasury(long amount) { this.treasury += amount; }
    public boolean takeTreasury(long amount) {
        if (treasury >= amount) { treasury -= amount; return true; }
        return false;
    }
    public long getCreatedAt() { return createdAt; }

    public int getWeeklyTax(EvropaStates plugin) {
        return weeklyTax;
    }
}
