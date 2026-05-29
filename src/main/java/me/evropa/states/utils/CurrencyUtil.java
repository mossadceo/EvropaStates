package me.evropa.states.utils;

import me.evropa.states.EvropaStates;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.Map;

public class CurrencyUtil {

    private CurrencyUtil() {}

    /**
     * Counts diamond ore equivalent in a player's inventory.
     * Netherite scrap is converted at the current exchange rate.
     */
    public static double getBalance(Player player) {
        EvropaStates plugin = EvropaStates.getInstance();
        double rate = plugin.getSpawnManager().getExchangeRate();
        int diamondOre = countItem(player, Material.DIAMOND_ORE)
                       + countItem(player, Material.DEEPSLATE_DIAMOND_ORE);
        int netheriteScrap = countItem(player, Material.NETHERITE_SCRAP);
        return diamondOre + (netheriteScrap / rate);
    }

    /**
     * Removes diamond ore (and/or netherite scrap) from player inventory.
     * Returns false if not enough.
     */
    public static boolean takeDiamondOre(Player player, int amount) {
        EvropaStates plugin = EvropaStates.getInstance();
        double rate = plugin.getSpawnManager().getExchangeRate();

        int diamondOre = countItem(player, Material.DIAMOND_ORE)
                       + countItem(player, Material.DEEPSLATE_DIAMOND_ORE);
        int netheriteScrap = countItem(player, Material.NETHERITE_SCRAP);
        double total = diamondOre + (netheriteScrap / rate);

        if (total < amount) return false;

        int toRemove = amount;

        // Take diamond ore first
        int removeOre = Math.min(toRemove, countItem(player, Material.DIAMOND_ORE));
        if (removeOre > 0) {
            player.getInventory().removeItem(new ItemStack(Material.DIAMOND_ORE, removeOre));
            toRemove -= removeOre;
        }
        if (toRemove > 0) {
            int removeDeep = Math.min(toRemove, countItem(player, Material.DEEPSLATE_DIAMOND_ORE));
            if (removeDeep > 0) {
                player.getInventory().removeItem(new ItemStack(Material.DEEPSLATE_DIAMOND_ORE, removeDeep));
                toRemove -= removeDeep;
            }
        }
        // If still need more, convert netherite scrap
        if (toRemove > 0) {
            int scrapNeeded = (int) Math.ceil(toRemove * rate);
            player.getInventory().removeItem(new ItemStack(Material.NETHERITE_SCRAP, scrapNeeded));
        }

        player.updateInventory();
        return true;
    }

    /**
     * Give diamond ore to player (drops on ground if inventory full).
     */
    public static void giveDiamondOre(Player player, int amount) {
        ItemStack stack = new ItemStack(Material.DIAMOND_ORE, amount);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
        if (!overflow.isEmpty()) {
            overflow.values().forEach(item ->
                player.getWorld().dropItemNaturally(player.getLocation(), item));
        }
    }

    private static int countItem(Player player, Material material) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == material) count += item.getAmount();
        }
        return count;
    }
}