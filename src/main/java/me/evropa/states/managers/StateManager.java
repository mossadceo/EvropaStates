package me.evropa.states.managers;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.State;
import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class StateManager {

    private final EvropaStates plugin;
    private final Map<String, State> states = new ConcurrentHashMap<>();
    // player uuid -> state id
    private final Map<UUID, String> playerStateMap = new ConcurrentHashMap<>();

    public StateManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        states.clear();
        playerStateMap.clear();
        try (Connection conn = plugin.getDatabase().getConnection()) {

            // Load states
            try (ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM states")) {
                while (rs.next()) {
                    State state = new State(
                        rs.getString("id"),
                        rs.getString("name"),
                        ChatColor.valueOf(rs.getString("color")),
                        rs.getString("color_hex"),
                        UUID.fromString(rs.getString("leader")),
                        rs.getLong("created_at")
                    );
                    state.setMotd(rs.getString("motd"));
                    state.setCapitalProvinceId(rs.getString("capital_province_id"));
                    state.setLastCapitalTransfer(rs.getLong("last_capital_transfer"));
                    state.setMayorsCanSetMotd(rs.getInt("mayors_can_set_motd") == 1);
                    state.setMayorsCanInviteKick(rs.getInt("mayors_can_invite_kick") == 1);
                    state.setMayorsCanRename(rs.getInt("mayors_can_rename") == 1);
                    state.setMayorsCanViewTreasury(rs.getInt("mayors_can_view_treasury") == 1);
                    state.setMayorsCanSetBanner(rs.getInt("mayors_can_set_banner") == 1);
                    state.setMayorsCanClaim(rs.getInt("mayors_can_claim") == 1);
                    state.setMayorsCanDelete(rs.getInt("mayors_can_delete") == 1);
                    state.setShowTreasuryOnMap(rs.getInt("show_treasury_on_map") == 1);
                    try { state.setTreasuryDiamondOre(rs.getLong("treasury_diamond_ore")); } catch (Exception ignored) {}
                    try { state.setTreasuryNetheriteScrap(rs.getLong("treasury_netherite_scrap")); } catch (Exception ignored) {}
                    try { state.setBannerItem(deserializeBannerItem(rs.getString("banner_item"))); } catch (Exception ignored) {}
                    states.put(state.getId(), state);
                }
            }

            // Load members
            try (ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM state_members")) {
                while (rs.next()) {
                    String stateId = rs.getString("state_id");
                    UUID uuid = UUID.fromString(rs.getString("player_uuid"));
                    String role = rs.getString("role");
                    State state = states.get(stateId);
                    if (state == null) continue;
                    switch (role) {
                        case "DEPUTY" -> state.getDeputies().add(uuid);
                        case "MEMBER" -> state.getMembers().add(uuid);
                    }
                    playerStateMap.put(uuid, stateId);
                }
            }
            // Also map leaders
            for (State s : states.values()) {
                playerStateMap.put(s.getLeader(), s.getId());
            }

        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load states", e);
        }
    }

    // =================== CRUD ===================

    public State createState(String name, ChatColor color, String colorHex,
                             UUID leader, String capitalProvinceId) {
        String id = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        State state = new State(id, name, color, colorHex, leader, now);
        state.setCapitalProvinceId(capitalProvinceId);

        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO states(id,name,color,color_hex,leader,motd,capital_province_id,created_at) VALUES(?,?,?,?,?,?,?,?)")) {
            ps.setString(1, id);
            ps.setString(2, name);
            ps.setString(3, color.name());
            ps.setString(4, colorHex);
            ps.setString(5, leader.toString());
            ps.setString(6, "");
            ps.setString(7, capitalProvinceId);
            ps.setLong(8, now);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to create state", e);
            return null;
        }

        states.put(id, state);
        playerStateMap.put(leader, id);
        plugin.getDatabase().log(leader.toString(), "CREATE_STATE", id, name);
        plugin.getDiscord().onStateCreated(state);
        plugin.getLuckPerms().updatePlayer(leader, state);
        return state;
    }

    public void deleteState(State state) {
        String id = state.getId();

        // Remove all provinces
        plugin.getProvinceManager().releaseAllProvincesOf(id);

        // Remove sea territories
        plugin.getSeaTerritoryManager().deleteAllOf(id);

        // Remove members from map
        for (UUID uuid : state.getAllMembers()) {
            playerStateMap.remove(uuid);
            plugin.getLuckPerms().removeStatePrefix(uuid);
        }

        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement deleteState = conn.prepareStatement("DELETE FROM states WHERE id=?");
             PreparedStatement deleteMembers = conn.prepareStatement("DELETE FROM state_members WHERE state_id=?")) {
            deleteState.setString(1, id);
            deleteState.executeUpdate();
            deleteMembers.setString(1, id);
            deleteMembers.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete state", e);
        }

        states.remove(id);
        plugin.getDatabase().log(state.getLeader().toString(), "DELETE_STATE", id, state.getName());
        plugin.getDiscord().onStateDeleted(state);
        plugin.getBlueMap().refreshAll();
    }

    public void saveState(State state) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("""
                UPDATE states SET name=?, color=?, color_hex=?, leader=?, motd=?,
                capital_province_id=?, last_capital_transfer=?,
                mayors_can_set_motd=?, mayors_can_invite_kick=?, mayors_can_rename=?,
                mayors_can_view_treasury=?, mayors_can_set_banner=?, mayors_can_claim=?,
                mayors_can_delete=?, show_treasury_on_map=?,
                treasury_diamond_ore=?, treasury_netherite_scrap=?, banner_item=? WHERE id=?
             """)) {
            ps.setString(1, state.getName());
            ps.setString(2, state.getColor().name());
            ps.setString(3, state.getColorHex());
            ps.setString(4, state.getLeader().toString());
            ps.setString(5, state.getMotd());
            ps.setString(6, state.getCapitalProvinceId());
            ps.setLong(7, state.getLastCapitalTransfer());
            ps.setInt(8, state.isMayorsCanSetMotd() ? 1 : 0);
            ps.setInt(9, state.isMayorsCanInviteKick() ? 1 : 0);
            ps.setInt(10, state.isMayorsCanRename() ? 1 : 0);
            ps.setInt(11, state.isMayorsCanViewTreasury() ? 1 : 0);
            ps.setInt(12, state.isMayorsCanSetBanner() ? 1 : 0);
            ps.setInt(13, state.isMayorsCanClaim() ? 1 : 0);
            ps.setInt(14, state.isMayorsCanDelete() ? 1 : 0);
            ps.setInt(15, state.isShowTreasuryOnMap() ? 1 : 0);
            ps.setLong(16, state.getTreasuryDiamondOre());
            ps.setLong(17, state.getTreasuryNetheriteScrap());
            ps.setString(18, serializeBannerItem(state.getBannerItem()));
            ps.setString(19, state.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save state", e);
        }
    }

    // =================== MEMBERS ===================

    public void addMember(State state, UUID uuid) {
        state.getMembers().add(uuid);
        playerStateMap.put(uuid, state.getId());
        saveMember(state.getId(), uuid, "MEMBER");
        plugin.getLuckPerms().updatePlayer(uuid, state);
        plugin.getDiscord().syncRoles(state);
        plugin.getDatabase().log(uuid.toString(), "JOIN_STATE", state.getId(), null);
    }

    public void removeMember(State state, UUID uuid) {
        state.getMembers().remove(uuid);
        state.getDeputies().remove(uuid);
        playerStateMap.remove(uuid);
        deleteMember(state.getId(), uuid);
        plugin.getLuckPerms().removeStatePrefix(uuid);
        plugin.getDiscord().syncRoles(state);
        plugin.getDatabase().log(uuid.toString(), "LEAVE_STATE", state.getId(), null);
    }

    public void promoteToDeputy(State state, UUID uuid) {
        state.getMembers().remove(uuid);
        state.getDeputies().add(uuid);
        saveMember(state.getId(), uuid, "DEPUTY");
        plugin.getLuckPerms().updatePlayer(uuid, state);
        plugin.getDatabase().log(state.getLeader().toString(), "PROMOTE_DEPUTY", state.getId(), uuid.toString());
    }

    public void demoteDeputy(State state, UUID uuid) {
        state.getDeputies().remove(uuid);
        state.getMembers().add(uuid);
        saveMember(state.getId(), uuid, "MEMBER");
        plugin.getLuckPerms().updatePlayer(uuid, state);
    }

    public void transferLeadership(State state, UUID newLeader) {
        UUID oldLeader = state.getLeader();
        state.getDeputies().remove(newLeader);
        state.getMembers().remove(newLeader);
        state.getMembers().add(oldLeader);
        state.setLeader(newLeader);
        playerStateMap.put(newLeader, state.getId());
        saveMember(state.getId(), oldLeader, "MEMBER");
        deleteMember(state.getId(), newLeader);
        saveState(state);
        plugin.getLuckPerms().updatePlayer(oldLeader, state);
        plugin.getLuckPerms().updatePlayer(newLeader, state);
        plugin.getDatabase().log(oldLeader.toString(), "TRANSFER_LEADERSHIP", state.getId(), newLeader.toString());
    }

    private void saveMember(String stateId, UUID uuid, String role) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO state_members(state_id,player_uuid,role) VALUES(?,?,?)")) {
            ps.setString(1, stateId);
            ps.setString(2, uuid.toString());
            ps.setString(3, role);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save member", e);
        }
    }

    private void deleteMember(String stateId, UUID uuid) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "DELETE FROM state_members WHERE state_id=? AND player_uuid=?")) {
            ps.setString(1, stateId);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete member", e);
        }
    }

    // =================== QUERY ===================

    public State getState(String id) { return states.get(id); }
    public State getStateByName(String name) {
        return states.values().stream()
            .filter(s -> s.getName().equalsIgnoreCase(name))
            .findFirst().orElse(null);
    }

    /**
     * Проверяет, занято ли название государства другим государством.
     * @param name      проверяемое имя
     * @param excludeId ID государства, которое исключить (null = не исключать)
     */
    public boolean isStateNameTaken(String name, String excludeId) {
        return states.values().stream()
            .filter(s -> excludeId == null || !s.getId().equals(excludeId))
            .anyMatch(s -> s.getName().equalsIgnoreCase(name));
    }
    public State getStateOf(UUID player) {
        String id = playerStateMap.get(player);
        return id != null ? states.get(id) : null;
    }
    public Collection<State> getAllStates() { return states.values(); }
    public boolean isInState(UUID player) { return playerStateMap.containsKey(player); }
    public Map<String, State> getStatesMap() { return states; }

    // Leaderboard helpers
    public List<State> getTopByProvinces() {
        List<State> list = new ArrayList<>(states.values());
        list.sort((a, b) -> {
            int pa = plugin.getProvinceManager().getProvinceCountOf(a.getId());
            int pb = plugin.getProvinceManager().getProvinceCountOf(b.getId());
            return Integer.compare(pb, pa);
        });
        return list;
    }

    public List<State> getTopByMembers() {
        List<State> list = new ArrayList<>(states.values());
        list.sort((a, b) -> Integer.compare(b.getAllMembers().size(), a.getAllMembers().size()));
        return list;
    }

    public List<State> getTopByTreasury() {
        List<State> list = new ArrayList<>(states.values());
        list.sort((a, b) -> {
            long ta = plugin.getProvinceManager().getTotalTreasuryOf(a.getId());
            long tb = plugin.getProvinceManager().getTotalTreasuryOf(b.getId());
            return Long.compare(tb, ta);
        });
        return list;
    }

    public List<State> getTopByOnline() {
        List<State> list = new ArrayList<>(states.values());
        list.sort((a, b) -> {
            int oa = (int) a.getAllMembers().stream()
                .filter(u -> plugin.getServer().getPlayer(u) != null).count();
            int ob = (int) b.getAllMembers().stream()
                .filter(u -> plugin.getServer().getPlayer(u) != null).count();
            return Integer.compare(ob, oa);
        });
        return list;
    }

    private String serializeBannerItem(ItemStack item) {
        if (item == null) return null;
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeObject(item);
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to serialize state banner", e);
            return null;
        }
    }

    private ItemStack deserializeBannerItem(String data) {
        if (data == null || data.isBlank()) return null;
        try (ByteArrayInputStream bytes = new ByteArrayInputStream(Base64.getDecoder().decode(data));
             BukkitObjectInputStream in = new BukkitObjectInputStream(bytes)) {
            Object object = in.readObject();
            return object instanceof ItemStack item ? item : null;
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Failed to deserialize state banner", e);
            return null;
        }
    }
}
