package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerQuitListener implements Listener {

    private final EvropaStates plugin;

    // UUID -> кол-во алмазной руды для возврата при следующем входе
    public static final Map<UUID, Integer> pendingRefunds = new ConcurrentHashMap<>();

    public PlayerQuitListener(EvropaStates plugin) { this.plugin = plugin; }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        SeaTerritoryBannerListener.clearPlayer(uuid);

        Object[] data = ChatListener.awaitingInput.remove(uuid);
        if (data == null) return;

        if ("state_create".equals(data[0])) {
            plugin.getLogger().info("[EvropaStates] Создание государства отменено для " + player.getName()
                + " — руда не списывалась, возврат не требуется.");
        }
    }

    /** Вызывается при входе игрока — возвращает руду если есть задолженность. */
    public static void processRefund(Player player, EvropaStates plugin) {
        UUID uuid = player.getUniqueId();

        // Проверяем in-memory
        Integer memAmount = pendingRefunds.remove(uuid);
        int amount = memAmount != null ? memAmount : 0;

        // Проверяем config (на случай рестарта)
        if (amount == 0 && plugin.getConfig().contains("refunds." + uuid)) {
            amount = plugin.getConfig().getInt("refunds." + uuid, 0);
        }

        if (amount <= 0) return;

        plugin.getConfig().set("refunds." + uuid, null);
        plugin.saveConfig();

        // Выдаём алмазную руду
        int finalAmount = amount;
        plugin.getServer().getRegionScheduler().run(plugin, player.getLocation(), t -> {
            var leftover = player.getInventory().addItem(new ItemStack(Material.DIAMOND_ORE, finalAmount));
            // Если инвентарь полный — дропаем
            leftover.values().forEach(item ->
                player.getWorld().dropItemNaturally(player.getLocation(), item));
            player.sendMessage("§aВам возвращено §b" + finalAmount
                + " §b💎 §aалмазной руды (создание государства было отменено).");
        });
    }
}
