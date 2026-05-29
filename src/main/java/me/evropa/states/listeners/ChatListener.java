package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import me.evropa.states.utils.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ChatListener implements Listener {

    private final EvropaStates plugin;
    public static final Map<UUID, Object[]> awaitingInput = new ConcurrentHashMap<>();

    public ChatListener(EvropaStates plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        Object[] data = awaitingInput.remove(uuid);
        if (data == null) return;

        event.setCancelled(true);
        String input = event.getMessage().trim();
        String action = (String) data[0];

        plugin.getServer().getRegionScheduler().run(plugin, player.getLocation(), task -> {
            switch (action) {

                // ── Создание государства ──────────────────────────────────────
                case "state_create" -> {
                    Province province = (Province) data[1];
                    int cost = data.length >= 3 ? (int) data[2] : plugin.getConfig().getInt("prices.create-state", 100);
                    if (input.length() < 3 || input.length() > 20) {
                        player.sendMessage("§cНазвание должно быть от 3 до 20 символов.");
                        GuiManager.playError(player); return;
                    }
                    // Проверка уникальности названия государства
                    if (plugin.getStateManager().isStateNameTaken(input, null)) {
                        player.sendMessage("§cГосударство с названием §e" + input + " §cуже существует.");
                        GuiManager.playError(player); return;
                    }
                    // Повторная проверка провинции (защита от race condition)
                    Province freshProvince = plugin.getProvinceManager().getProvince(province.getId());
                    if (freshProvince == null || freshProvince.getType() != Province.Type.NEUTRAL || freshProvince.getStateId() != null) {
                        player.sendMessage("§cПровинция §e" + province.getName() + " §cуже занята или недоступна.");
                        GuiManager.playError(player); return;
                    }
                    // Списываем алмазы ТОЛЬКО сейчас — после ввода названия
                    if (!me.evropa.states.utils.CurrencyUtil.takeDiamondOre(player, cost)) {
                        player.sendMessage("§cНедостаточно §b💎§c. Нужно §e" + cost + "§c.");
                        GuiManager.playError(player); return;
                    }
                    State state = plugin.getStateManager().createState(
                        input, org.bukkit.ChatColor.WHITE, "FFFFFF", uuid, province.getId());
                    if (state != null) {
                        // Занимаем провинцию и назначаем мэром главу
                        if (!plugin.getProvinceManager().claimProvince(freshProvince, state, uuid)) {
                            plugin.getStateManager().deleteState(state);
                            me.evropa.states.utils.CurrencyUtil.giveDiamondOre(player, cost);
                            player.sendMessage("§cПровинция уже занята или недоступна. Руда возвращена.");
                            GuiManager.playError(player); return;
                        }
                        plugin.getProvinceManager().setMayor(freshProvince, uuid);
                        state.setCapitalProvinceId(freshProvince.getId());
                        plugin.getStateManager().saveState(state);
                        player.sendMessage("§aГосударство §e" + input + " §aуспешно создано!");
                        player.sendMessage("§7Столица: §f" + freshProvince.getName());
                        // Звук кузнечного стола
                        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_SMITHING_TABLE_USE, 1.0f, 1.0f);
                        GuiManager.playSuccess(player);
                        plugin.getLuckPerms().updatePlayer(uuid, state);
                    } else {
                        // Возврат алмазов если createState завершился с ошибкой
                        me.evropa.states.utils.CurrencyUtil.giveDiamondOre(player, cost);
                        player.sendMessage("§cОшибка при создании государства.");
                        GuiManager.playError(player);
                    }
                }

                // ── MOTD ────────────────────────────────────────────────────
                case "state_setmotd" -> {
                    State state = (State) data[1];
                    if ("reset".equalsIgnoreCase(input)) {
                        state.setMotd("");
                        player.sendMessage("§aMOTD сброшен.");
                    } else if (input.length() > 96) {
                        player.sendMessage("§cMOTD не может быть длиннее 96 символов.");
                        GuiManager.playError(player); return;
                    } else {
                        state.setMotd(ChatColor.translateAlternateColorCodes('&', input));
                        player.sendMessage("§aMOTD изменён: §f" + state.getMotd());
                    }
                    plugin.getStateManager().saveState(state);
                    GuiManager.playSuccess(player);
                }

                // ── Расформирование ──────────────────────────────────────────
                case "state_disband_confirm" -> {
                    State state = (State) data[1];
                    if ("cancel".equalsIgnoreCase(input)) {
                        player.sendMessage("§7Расформирование отменено.");
                        return;
                    }
                    if (!input.equals(state.getName())) {
                        player.sendMessage("§cНеверное название. Введите §e" + state.getName() + " §cдля подтверждения.");
                        GuiManager.playError(player); return;
                    }
                    if (!state.isLeader(uuid)) {
                        player.sendMessage("§cТолько глава может расформировать государство.");
                        GuiManager.playError(player); return;
                    }
                    String stateName = state.getName();
                    // Оповещаем всех участников
                    for (java.util.UUID memberUuid : state.getAllMembers()) {
                        var online = plugin.getServer().getPlayer(memberUuid);
                        if (online != null)
                            online.sendMessage("§cГосударство §e" + stateName + " §cрасформировано.");
                    }
                    plugin.getStateManager().deleteState(state);
                    player.sendMessage("§aГосударство §e" + stateName + " §aрасформировано.");
                    GuiManager.playSuccess(player);
                }

                // ── Переименование провинции ─────────────────────────────────
                case "province_rename" -> {
                    Province province = (Province) data[1];
                    if (input.length() < 2 || input.length() > 20) {
                        player.sendMessage("§cНазвание: 2–20 символа.");
                        GuiManager.playError(player); return;
                    }
                    // Проверка уникальности названия провинции
                    Province existing = plugin.getProvinceManager().getProvinceByName(input);
                    if (existing != null && !existing.getId().equals(province.getId())) {
                        player.sendMessage("§cПровинция с названием §e" + input + " §cуже существует.");
                        GuiManager.playError(player); return;
                    }
                    String old = province.getName();
                    province.setName(input);
                    plugin.getProvinceManager().saveProvince(province);
                    State st = province.getStateId() != null
                        ? plugin.getStateManager().getState(province.getStateId()) : null;
                    plugin.getBlueMap().updateProvince(province, st);
                    player.sendMessage("§aПровинция переименована: §e" + old + " §a→ §e" + input);
                    GuiManager.playSuccess(player);
                }

                // ── Назначение мэра ──────────────────────────────────────────
                case "province_setmayor" -> {
                    Province province = (Province) data[1];
                    if (province.getType() == Province.Type.SEA) {
                        player.sendMessage("§cМорская провинция не может иметь мэра.");
                        GuiManager.playError(player); return;
                    }
                    State state = province.getStateId() != null
                        ? plugin.getStateManager().getState(province.getStateId()) : null;
                    if (state == null) return;
                    if ("none".equalsIgnoreCase(input) || "никто".equalsIgnoreCase(input)) {
                        plugin.getProvinceManager().setMayor(province, null);
                        player.sendMessage("§aМэр провинции §e" + province.getName() + " §aснят.");
                        GuiManager.playSuccess(player); return;
                    }
                    Player target = Bukkit.getPlayer(input);
                    if (target == null || !state.isMember(target.getUniqueId())) {
                        player.sendMessage("§cИгрок §e" + input + " §cне найден или не в государстве.");
                        GuiManager.playError(player); return;
                    }
                    plugin.getProvinceManager().setMayor(province, target.getUniqueId());
                    player.sendMessage("§aМэром провинции §e" + province.getName()
                        + " §aназначен §e" + target.getName() + "§a.");
                    target.sendMessage("§aВы назначены §6мэром §aпровинции §e" + province.getName() + "§a!");
                    GuiManager.playSuccess(target);
                    GuiManager.playSuccess(player);
                }

                // ── Переименование государства ───────────────────────────────
                case "state_rename" -> {
                    State state = (State) data[1];
                    if (input.length() < 3 || input.length() > 20) {
                        player.sendMessage("§cНазвание: 3–20 символов.");
                        GuiManager.playError(player); return;
                    }
                    if (plugin.getStateManager().isStateNameTaken(input, state.getId())) {
                        player.sendMessage("§cТакое название уже занято.");
                        GuiManager.playError(player); return;
                    }
                    state.setName(input);
                    plugin.getStateManager().saveState(state);
                    player.sendMessage("§aНазвание государства успешно изменено на §e" + input + "§a.");
                    GuiManager.playSuccess(player);
                }

                // ── Казна: пополнить алмазами ────────────────────────────────
                case "treasury_add_dia" -> {
                    State state = (State) data[1];
                    int amount = parseInt(input, player); if (amount < 1) return;
                    if (!CurrencyUtil.takeDiamondOre(player, amount)) {
                        player.sendMessage("§cНедостаточно §b💎§c в инвентаре.");
                        GuiManager.playError(player); return;
                    }
                    state.addDiamondOre(amount);
                    plugin.getStateManager().saveState(state);
                    player.sendMessage("§aВы положили §b" + amount + " §b💎 §aв казну §e" + state.getName() + "§a.");
                    GuiManager.playSuccess(player);
                }

                // ── Казна: пополнить незер ломом ─────────────────────────────
                case "treasury_add_scrap" -> {
                    State state = (State) data[1];
                    int amount = parseInt(input, player); if (amount < 1) return;
                    int have = countInv(player, Material.NETHERITE_SCRAP);
                    if (have < amount) {
                        player.sendMessage("§cНедостаточно §5🔩§c. В инвентаре: §e" + have);
                        GuiManager.playError(player); return;
                    }
                    player.getInventory().removeItem(new ItemStack(Material.NETHERITE_SCRAP, amount));
                    player.updateInventory();
                    state.addNetheriteScrap(amount);
                    plugin.getStateManager().saveState(state);
                    player.sendMessage("§aВы положили §5" + amount + " §5🔩 §aв казну §e" + state.getName() + "§a.");
                    GuiManager.playSuccess(player);
                }

                // ── Казна: снять алмазы ──────────────────────────────────────
                case "treasury_remove_dia" -> {
                    State state = (State) data[1];
                    int amount = parseInt(input, player); if (amount < 1) return;
                    if (!state.takeDiamondOre(amount)) {
                        player.sendMessage("§cВ казне только §b" + state.getTreasuryDiamondOre() + " §b💎§c.");
                        GuiManager.playError(player); return;
                    }
                    plugin.getStateManager().saveState(state);
                    CurrencyUtil.giveDiamondOre(player, amount);
                    player.sendMessage("§aВы сняли §b" + amount + " §b💎 §aиз казны.");
                    GuiManager.playSuccess(player);
                }

                // ── Казна: снять незер лом ───────────────────────────────────
                case "treasury_remove_scrap" -> {
                    State state = (State) data[1];
                    int amount = parseInt(input, player); if (amount < 1) return;
                    if (!state.takeNetheriteScrap(amount)) {
                        player.sendMessage("§cВ казне только §5" + state.getTreasuryNetheriteScrap() + " §5🔩§c.");
                        GuiManager.playError(player); return;
                    }
                    plugin.getStateManager().saveState(state);
                    var map = player.getInventory().addItem(new ItemStack(Material.NETHERITE_SCRAP, amount));
                    map.values().forEach(it -> player.getWorld().dropItemNaturally(player.getLocation(), it));
                    player.sendMessage("§aВы сняли §5" + amount + " §5🔩 §aиз казны.");
                    GuiManager.playSuccess(player);
                }
            }
        });
    }

    private int parseInt(String s, Player p) {
        try {
            int v = Integer.parseInt(s);
            if (v < 1) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException e) {
            p.sendMessage("§cНеверное число: §e" + s);
            GuiManager.playError(p);
            return 0;
        }
    }

    private int countInv(Player player, Material mat) {
        int n = 0;
        for (var it : player.getInventory().getContents())
            if (it != null && it.getType() == mat) n += it.getAmount();
        return n;
    }
}
