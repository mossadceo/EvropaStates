package me.evropa.states.models;

import org.bukkit.Material;

public class MarketItem {

    private final String id;
    private String displayName;
    private Material material;
    private String category;
    private double minPrice;     // minimum price in diamond ore units

    public MarketItem(String id, String displayName, Material material, String category, double minPrice) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.category = category;
        this.minPrice = minPrice;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public double getMinPrice() { return minPrice; }
    public void setMinPrice(double minPrice) { this.minPrice = minPrice; }
}