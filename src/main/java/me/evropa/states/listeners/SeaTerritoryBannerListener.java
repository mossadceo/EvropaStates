package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.managers.SeaTerritoryManager;
import me.evropa.states.models.State;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SeaTerritoryBannerListener implements Listener {

    private static final long BANNER_COOLDOWN_MILLIS = 3000;
    private static final Map<UUID, Location> pendingBanners = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastBannerClick = new ConcurrentHashMap<>();

    private final EvropaStates plugin;

    public SeaTerritoryBannerListener(EvropaStates plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onBannerRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null || !isBanner(block.getType())) return;

        Player player = event.getPlayer();
        event.setCancelled(true);
        long now = System.currentTimeMillis();
        Long lastClick = lastBannerClick.get(player.getUniqueId());
        if (lastClick != null) {
            long elapsed = now - lastClick;
            if (elapsed >= 0 && elapsed < BANNER_COOLDOWN_MILLIS) {
                player.sendMessage("§cПодождите немного перед повторным созданием морской территории.");
                GuiManager.playError(player);
                return;
            }
            lastBannerClick.remove(player.getUniqueId());
        }

        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) {
            player.sendMessage("§cСоздавать морские территории могут только участники государства.");
            GuiManager.playError(player);
            return;
        }
        if (!state.isPrivileged(player.getUniqueId())) {
            player.sendMessage("§cТолько глава и заместители государства могут создавать морские территории.");
            GuiManager.playError(player);
            return;
        }

        String validationError = plugin.getSeaTerritoryManager()
            .validateBannerLocation(block, SeaTerritoryManager.Tier.SMALL);
        if (validationError != null) {
            player.sendMessage(validationError);
            GuiManager.playError(player);
            return;
        }

        pendingBanners.put(player.getUniqueId(), block.getLocation());
        lastBannerClick.put(player.getUniqueId(), now);
        plugin.getGuiManager().openSeaTerritoryGui(player);
    }

    public static Location consumePendingBanner(UUID playerId) {
        return pendingBanners.remove(playerId);
    }

    public static void clearPlayer(UUID playerId) {
        pendingBanners.remove(playerId);
        lastBannerClick.remove(playerId);
    }

    public static void clearAll() {
        pendingBanners.clear();
        lastBannerClick.clear();
    }

    public static boolean isBanner(Material material) {
        return Tag.BANNERS.isTagged(material);
    }
}
