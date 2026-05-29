package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ProvinceEntryListener implements Listener {

    private final EvropaStates plugin;
    private final Map<UUID, String> lastProvince = new ConcurrentHashMap<>();

    public ProvinceEntryListener(EvropaStates plugin) { this.plugin = plugin; }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        Province province = plugin.getProvinceManager().getProvinceAt(event.getTo());
        String regionNow = province != null ? province.getRegionName() : null;
        String regionBefore = lastProvince.get(uuid);

        if (Objects.equals(regionNow, regionBefore)) return;
        if (regionNow == null) lastProvince.remove(uuid);
        else lastProvince.put(uuid, province.getRegionName());

        if (province == null) return;

        plugin.getServer().getRegionScheduler().run(plugin, event.getTo(), t -> {
            // ── Спавн ──────────────────────────────────────────────────────
            if (province.getType() == Province.Type.SPAWN
                || province.getName().equalsIgnoreCase("Spawn")) {
                String leaderName = "§7Не назначен";
                UUID leaderId = plugin.getSpawnManager().getSpawnLeaderId();
                if (leaderId != null) {
                    var op = plugin.getServer().getOfflinePlayer(leaderId);
                    if (op.getName() != null) leaderName = "§e" + op.getName();
                }
                player.sendMessage("§8§m                                        ");
                player.sendMessage("§6  ⚑ Добро пожаловать на Спавн!");
                player.sendMessage("§8§m                                        ");
                player.sendMessage("§7  Глава спавна: " + leaderName);
                player.sendMessage("§8§m                                        ");
                return;
            }

            // ── Нейтральная ────────────────────────────────────────────────
            if (province.getType() == Province.Type.NEUTRAL) {
                player.sendMessage("§7⚐ Нейтральная территория: §f" + province.getName());
                return;
            }

            // ── Провинция государства ──────────────────────────────────────
            if (province.getType() == Province.Type.STATE) {
                State state = province.getStateId() != null
                    ? plugin.getStateManager().getState(province.getStateId()) : null;
                if (state == null) return;

                String mayor = province.getMayorId() != null
                    ? plugin.getServer().getOfflinePlayer(province.getMayorId()).getName() : "Нет";

                player.sendMessage("§8§m                                        ");
                player.sendMessage(state.getColor() + "  ⚑ " + state.getName()
                    + " §7— §f" + province.getName());
                player.sendMessage("§8§m                                        ");
                if (mayor != null && !mayor.equals("Нет"))
                    player.sendMessage("§7  Мэр: §e" + mayor);
                // MOTD государства
                if (!state.getMotd().isEmpty())
                    player.sendMessage("§7  MOTD: §f" + state.getMotd());
                player.sendMessage("§8§m                                        ");
            }

            // ── Морская провинция государства ────────────────────────────────
            if (province.getType() == Province.Type.SEA) {
                State state = province.getStateId() != null
                    ? plugin.getStateManager().getState(province.getStateId()) : null;
                if (state == null) return;

                player.sendMessage("§8§m                                        ");
                player.sendMessage(state.getColor() + "  ⚓ " + state.getName()
                    + " §7— §9" + province.getName());
                player.sendMessage("§8§m                                        ");
                if (!state.getMotd().isEmpty())
                    player.sendMessage("§7  MOTD: §f" + state.getMotd());
                player.sendMessage("§8§m                                        ");
            }
        });
    }
}
