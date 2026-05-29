package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.State;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public class PlayerJoinListener implements Listener {
    private final EvropaStates plugin;
    public PlayerJoinListener(EvropaStates plugin) { this.plugin = plugin; }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        // Возврат руды если создание государства было прервано дисконнектом
        me.evropa.states.listeners.PlayerQuitListener.processRefund(player, plugin);

        plugin.getServer().getRegionScheduler().run(plugin, player.getLocation(), t -> {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());

            player.sendMessage("§8§m                                        ");
            player.sendMessage("§6  ⚑ EVROPA MC §7— Сервер государств");
            player.sendMessage("§8§m                                        ");

            if (state != null) {
                player.sendMessage(state.getColor() + "  Государство: §f" + state.getName());
                if (!state.getMotd().isEmpty())
                    player.sendMessage("§7  MOTD: §f" + state.getMotd());
                player.sendMessage("§7  Провинций: §f"
                    + plugin.getProvinceManager().getProvinceCountOf(state.getId()));
                player.sendMessage("§7  Казна: §b"
                    + state.getTreasuryDiamondOre() + " §b💎  §5"
                    + state.getTreasuryNetheriteScrap() + " §5🔩");
            } else {
                player.sendMessage("§7  Вы не состоите в государстве.");
                player.sendMessage("§7  Используйте §e/state menu §7для создания.");
            }
            player.sendMessage("§8§m                                        ");

            if (state != null) plugin.getLuckPerms().updatePlayer(player.getUniqueId(), state);
        });
    }
}
