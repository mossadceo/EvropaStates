package me.evropa.states.models;

import org.bukkit.ChatColor;

import java.util.*;

public class State {

    private final String id;
    private String name;
    private ChatColor color;
    private String colorHex;
    private UUID leader;
    private final Set<UUID> deputies = new HashSet<>();
    private final Set<UUID> members = new HashSet<>();
    private String motd = "";
    private String capitalProvinceId;
    private long createdAt;
    private long lastCapitalTransfer = 0;

    // Казна — отдельно алмазная руда и незер лом
    private long treasuryDiamondOre = 0;
    private long treasuryNetheriteScrap = 0;

    // Права мэров
    private boolean mayorsCanSetMotd = false;
    private boolean mayorsCanInviteKick = false;
    private boolean mayorsCanRename = false;
    private boolean mayorsCanViewTreasury = false;
    private boolean mayorsCanSetBanner = false;
    private boolean mayorsCanClaim = false;
    private boolean mayorsCanDelete = false;

    private boolean showTreasuryOnMap = false;
    private transient org.bukkit.inventory.ItemStack bannerItem = null;

    public org.bukkit.inventory.ItemStack getBannerItem() { return bannerItem; }
    public void setBannerItem(org.bukkit.inventory.ItemStack item) { this.bannerItem = item; }

    public State(String id, String name, ChatColor color, String colorHex, UUID leader, long createdAt) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.colorHex = colorHex;
        this.leader = leader;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public ChatColor getColor() { return color; }
    public void setColor(ChatColor color) { this.color = color; }
    public String getColorHex() { return colorHex; }
    public void setColorHex(String colorHex) { this.colorHex = colorHex; }
    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }
    public Set<UUID> getDeputies() { return deputies; }
    public Set<UUID> getMembers() { return members; }
    public String getMotd() { return motd != null ? motd : ""; }
    public void setMotd(String motd) {
        this.motd = motd != null && motd.length() > 96 ? motd.substring(0, 96) : motd;
    }
    public String getCapitalProvinceId() { return capitalProvinceId; }
    public void setCapitalProvinceId(String capitalProvinceId) { this.capitalProvinceId = capitalProvinceId; }
    public long getCreatedAt() { return createdAt; }
    public long getLastCapitalTransfer() { return lastCapitalTransfer; }
    public void setLastCapitalTransfer(long lastCapitalTransfer) { this.lastCapitalTransfer = lastCapitalTransfer; }

    // Казна
    public long getTreasuryDiamondOre() { return treasuryDiamondOre; }
    public void setTreasuryDiamondOre(long v) { this.treasuryDiamondOre = v; }
    public void addDiamondOre(long v) { this.treasuryDiamondOre += v; }
    public boolean takeDiamondOre(long v) {
        if (treasuryDiamondOre < v) return false;
        treasuryDiamondOre -= v;
        return true;
    }

    public long getTreasuryNetheriteScrap() { return treasuryNetheriteScrap; }
    public void setTreasuryNetheriteScrap(long v) { this.treasuryNetheriteScrap = v; }
    public void addNetheriteScrap(long v) { this.treasuryNetheriteScrap += v; }
    public boolean takeNetheriteScrap(long v) {
        if (treasuryNetheriteScrap < v) return false;
        treasuryNetheriteScrap -= v;
        return true;
    }

    /** Форматированная строка казны */
    public String formatTreasury() {
        return "§b💎 " + treasuryDiamondOre + "  §5🔩 " + treasuryNetheriteScrap;
    }

    public boolean isMember(UUID uuid) {
        return uuid.equals(leader) || deputies.contains(uuid) || members.contains(uuid);
    }
    public boolean isDeputy(UUID uuid) { return deputies.contains(uuid); }
    public boolean isLeader(UUID uuid) { return uuid.equals(leader); }
    public boolean isPrivileged(UUID uuid) { return isLeader(uuid) || isDeputy(uuid); }

    public Set<UUID> getAllMembers() {
        Set<UUID> all = new HashSet<>();
        all.add(leader);
        all.addAll(deputies);
        all.addAll(members);
        return all;
    }

    public boolean isMayorsCanSetMotd() { return mayorsCanSetMotd; }
    public void setMayorsCanSetMotd(boolean v) { this.mayorsCanSetMotd = v; }
    public boolean isMayorsCanInviteKick() { return mayorsCanInviteKick; }
    public void setMayorsCanInviteKick(boolean v) { this.mayorsCanInviteKick = v; }
    public boolean isMayorsCanRename() { return mayorsCanRename; }
    public void setMayorsCanRename(boolean v) { this.mayorsCanRename = v; }
    public boolean isMayorsCanViewTreasury() { return mayorsCanViewTreasury; }
    public void setMayorsCanViewTreasury(boolean v) { this.mayorsCanViewTreasury = v; }
    public boolean isMayorsCanSetBanner() { return mayorsCanSetBanner; }
    public void setMayorsCanSetBanner(boolean v) { this.mayorsCanSetBanner = v; }
    public boolean isMayorsCanClaim() { return mayorsCanClaim; }
    public void setMayorsCanClaim(boolean v) { this.mayorsCanClaim = v; }
    public boolean isMayorsCanDelete() { return mayorsCanDelete; }
    public void setMayorsCanDelete(boolean v) { this.mayorsCanDelete = v; }
    public boolean isShowTreasuryOnMap() { return showTreasuryOnMap; }
    public void setShowTreasuryOnMap(boolean v) { this.showTreasuryOnMap = v; }

    public String getFormattedTag() { return color + name; }

    public String getRolePrefix(UUID uuid) {
        // Цвет ника всегда белый §f, только иконка роли крашена
        if (isLeader(uuid)) return "§6♛ " + color + name + " §f";
        if (isDeputy(uuid)) return "§a✦ " + color + name + " §f";
        return color + name + " §f";
    }
}
