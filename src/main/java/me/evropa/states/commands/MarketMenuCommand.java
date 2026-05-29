package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

public class MarketMenuCommand implements CommandExecutor {
    private final EvropaStates plugin;
    public MarketMenuCommand(EvropaStates plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return true; }
        if (!player.hasPermission("evropastates.admin") &&
            !plugin.getSpawnManager().isSpawnLeader(player.getUniqueId())) {
            player.sendMessage("§cНет доступа."); return true;
        }

        Inventory inv = Bukkit.createInventory(null, 27, "§6Управление рынком");
        ItemStack info = new ItemStack(Material.GOLD_INGOT);
        ItemMeta meta = info.getItemMeta();
        meta.setDisplayName("§eКурс");
        meta.setLore(Arrays.asList("§71 алм. руда = §f" + plugin.getSpawnManager().getExchangeRate() + " незерит. лом",
            "§7Товаров: §f" + plugin.getMarketManager().getAllItems().size()));
        info.setItemMeta(meta);
        inv.setItem(13, info);

        player.openInventory(inv);
        return true;
    }
}
