package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.MarketItem;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

public class MarketCommand implements CommandExecutor {
    private final EvropaStates plugin;
    public MarketCommand(EvropaStates plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        sender.sendMessage("§6=== Минимальные рыночные цены ===");
        sender.sendMessage("§7Курс: §e1 алм. руда = " + plugin.getSpawnManager().getExchangeRate() + " незерит. лом");
        Map<String, List<MarketItem>> byCategory = plugin.getMarketManager().getByCategory();
        for (Map.Entry<String, List<MarketItem>> entry : byCategory.entrySet()) {
            sender.sendMessage("§6§l" + entry.getKey());
            for (MarketItem item : entry.getValue()) {
                sender.sendMessage("§7  " + item.getDisplayName() + ": §eмин. " + item.getMinPrice() + " 💎");
            }
        }
        return true;
    }
}
