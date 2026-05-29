package me.evropa.states.managers;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.MarketItem;
import org.bukkit.Material;

import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class MarketManager {

    private final EvropaStates plugin;
    private final Map<String, MarketItem> items = new ConcurrentHashMap<>();

    public MarketManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        items.clear();
        try (Connection conn = plugin.getDatabase().getConnection();
             ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM market_items")) {
            while (rs.next()) {
                Material mat = Material.matchMaterial(rs.getString("material"));
                if (mat == null) mat = Material.STONE;
                MarketItem item = new MarketItem(
                    rs.getString("id"),
                    rs.getString("display_name"),
                    mat,
                    rs.getString("category"),
                    rs.getDouble("min_price")
                );
                items.put(item.getId(), item);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load market items", e);
        }

        if (items.isEmpty()) loadDefaults();
    }

    private void loadDefaults() {
        addItem("diamond", "Алмаз", Material.DIAMOND, "Материалы", 1.0);
        addItem("diamond_ore", "Алмазная руда", Material.DIAMOND_ORE, "Руды", 1.0);
        addItem("netherite_scrap", "Незеритовый лом", Material.NETHERITE_SCRAP, "Нижний мир", 1.0);
        addItem("netherite_ingot", "Незеритовый слиток", Material.NETHERITE_INGOT, "Нижний мир", 4.0);
        addItem("iron_ingot", "Железный слиток", Material.IRON_INGOT, "Металлы", 0.3);
        addItem("gold_ingot", "Золотой слиток", Material.GOLD_INGOT, "Металлы", 0.5);
        addItem("emerald", "Изумруд", Material.EMERALD, "Материалы", 0.8);
    }

    public MarketItem addItem(String id, String displayName, Material material,
                              String category, double minPrice) {
        MarketItem item = new MarketItem(id, displayName, material, category, minPrice);
        items.put(id, item);
        saveItem(item);
        return item;
    }

    public void removeItem(String id) {
        items.remove(id);
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM market_items WHERE id=?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to remove market item", e);
        }
        plugin.getDatabase().log("system", "REMOVE_MARKET_ITEM", id, null);
    }

    public void saveItem(MarketItem item) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO market_items(id,display_name,material,category,min_price) VALUES(?,?,?,?,?)")) {
            ps.setString(1, item.getId());
            ps.setString(2, item.getDisplayName());
            ps.setString(3, item.getMaterial().name());
            ps.setString(4, item.getCategory());
            ps.setDouble(5, item.getMinPrice());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save market item", e);
        }
    }

    public Collection<MarketItem> getAllItems() { return items.values(); }
    public MarketItem getItem(String id) { return items.get(id); }

    public Map<String, List<MarketItem>> getByCategory() {
        Map<String, List<MarketItem>> map = new LinkedHashMap<>();
        for (MarketItem item : items.values()) {
            map.computeIfAbsent(item.getCategory(), k -> new ArrayList<>()).add(item);
        }
        return map;
    }
}