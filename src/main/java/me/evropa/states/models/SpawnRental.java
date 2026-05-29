package me.evropa.states.models;

import java.util.UUID;

public class SpawnRental {

    private final String id;
    private String regionName;
    private String worldName;
    private UUID tenantId;        // null = free
    private String tenantStateId; // null if individual
    private long weeklyPrice;     // in diamond ore units
    private long treasury;
    private int freeWeeks;        // granted free weeks by admin
    private long createdAt;

    public SpawnRental(String id, String regionName, String worldName,
                       long weeklyPrice, long createdAt) {
        this.id = id;
        this.regionName = regionName;
        this.worldName = worldName;
        this.weeklyPrice = weeklyPrice;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getRegionName() { return regionName; }
    public String getWorldName() { return worldName; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public String getTenantStateId() { return tenantStateId; }
    public void setTenantStateId(String tenantStateId) { this.tenantStateId = tenantStateId; }
    public long getWeeklyPrice() { return weeklyPrice; }
    public void setWeeklyPrice(long weeklyPrice) { this.weeklyPrice = weeklyPrice; }
    public long getTreasury() { return treasury; }
    public void setTreasury(long treasury) { this.treasury = treasury; }
    public void addToTreasury(long amount) { this.treasury += amount; }
    public boolean takeTreasury(long amount) {
        if (treasury >= amount) { treasury -= amount; return true; }
        return false;
    }
    public int getFreeWeeks() { return freeWeeks; }
    public void setFreeWeeks(int freeWeeks) { this.freeWeeks = freeWeeks; }
    public long getCreatedAt() { return createdAt; }

    public boolean isOccupied() { return tenantId != null; }
    public boolean hasFreeWeeks() { return freeWeeks > 0; }
}