package me.evropa.states.gui;

import me.evropa.states.EvropaStates;
import me.evropa.states.listeners.ChatListener;
import me.evropa.states.models.State;
import me.evropa.states.utils.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

/**
 * Многошаговое GUI для управления казной.
 *
 * Шаг 1: Пополнить / Снять
 * Шаг 2: Алмазная руда / Незерит лом
 * Шаг 3: Ввод числа в чат
 */
public class BalanceGui implements Listener {

    public static final String TAG_MAIN   = "§0§B§M";  // Balance Main
    public static final String TAG_ADD    = "§0§B§A";  // Balance Add
    public static final String TAG_REMOVE = "§0§B§R";  // Balance Remove

    private final EvropaStates plugin;

    public BalanceGui(EvropaStates plugin) { this.plugin = plugin; }

    // ── Шаг 1: Главное меню казны ──────────────────────────────────────
    public void openMain(Player player, State state) {
        boolean priv = state.isPrivileged(player.getUniqueId());
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_MAIN + "§6💎 Казна " + state.getName());
        fill(inv, glass("§8"));

        // Инфо
        item(inv, 13, Material.GOLD_BLOCK, "§6Баланс казны",
            "§b💎 Алмазная руда: §f" + state.getTreasuryDiamondOre(),
            "§5🔩 Незерит лом: §f" + state.getTreasuryNetheriteScrap(),
            "",
            "§7Налог/нед: §c" + weeklyTax(state) + " §b💎");

        item(inv, 10, Material.LIME_CONCRETE, "§a+ Пополнить казну",
            "§7Добавить руду или лом", "", "§eНажмите");

        if (priv) {
            item(inv, 16, Material.RED_CONCRETE, "§c- Снять с казны",
                "§7Забрать руду или лом", "", "§eНажмите");
        } else {
            item(inv, 16, Material.RED_STAINED_GLASS_PANE, "§7Снять с казны",
                "§cТолько глава и заместители");
        }

        item(inv, 22, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ── Шаг 2: Выбор типа (добавить) ──────────────────────────────────
    public void openAddType(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_ADD + "§a+ Пополнить казну");
        fill(inv, glass("§a"));

        int oreCount = countOre(player);
        int scrapCount = countScrap(player);

        item(inv, 11, Material.DIAMOND_ORE, "§b💎 Алмазная руда",
            "§7В инвентаре: §f" + oreCount + " §b💎",
            "§7В казне: §f" + state.getTreasuryDiamondOre(),
            "", "§eНажмите и введите кол-во");

        item(inv, 15, Material.NETHERITE_SCRAP, "§5🔩 Незерит лом",
            "§7В инвентаре: §f" + scrapCount + " §5🔩",
            "§7В казне: §f" + state.getTreasuryNetheriteScrap(),
            "", "§eНажмите и введите кол-во");

        item(inv, 22, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ── Шаг 2: Выбор типа (снять) ──────────────────────────────────────
    public void openRemoveType(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_REMOVE + "§c- Снять с казны");
        fill(inv, glass("§c"));

        item(inv, 11, Material.DIAMOND_ORE, "§b💎 Алмазная руда",
            "§7В казне: §f" + state.getTreasuryDiamondOre() + " §b💎",
            "", "§eНажмите и введите кол-во");

        item(inv, 15, Material.NETHERITE_SCRAP, "§5🔩 Незерит лом",
            "§7В казне: §f" + state.getTreasuryNetheriteScrap() + " §5🔩",
            "", "§eНажмите и введите кол-во");

        item(inv, 22, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ── Обработка кликов ────────────────────────────────────────────────
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        String title = e.getView().getTitle();

        if (!title.startsWith(TAG_MAIN) && !title.startsWith(TAG_ADD)
            && !title.startsWith(TAG_REMOVE)) return;

        e.setCancelled(true);
        if (e.getRawSlot() >= e.getInventory().getSize()) return;
        if (e.getCurrentItem() == null || e.getCurrentItem().getType() == Material.AIR) return;

        int slot = e.getRawSlot();
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.closeInventory(); return; }

        // ── Главное меню ──────────────────────────────────────────────
        if (title.startsWith(TAG_MAIN)) {
            switch (slot) {
                case 10 -> openAddType(player, state);
                case 16 -> {
                    if (!state.isPrivileged(player.getUniqueId())) {
                        GuiManager.playError(player); return;
                    }
                    openRemoveType(player, state);
                }
                case 22 -> plugin.getGuiManager().openStateMenu(player);
            }
        }

        // ── Пополнить: выбор типа ─────────────────────────────────────
        else if (title.startsWith(TAG_ADD)) {
            switch (slot) {
                case 11 -> { // Алмазная руда
                    player.closeInventory();
                    int have = countOre(player);
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_add_dia", state});
                    player.sendMessage("§6Сколько §b💎 §6алм. руды положить? (в инвентаре: §f" + have + "§6):");
                }
                case 15 -> { // Незерит лом
                    player.closeInventory();
                    int have = countScrap(player);
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_add_scrap", state});
                    player.sendMessage("§6Сколько §5🔩 §6незерит. лома положить? (в инвентаре: §f" + have + "§6):");
                }
                case 22 -> openMain(player, state);
            }
        }

        // ── Снять: выбор типа ─────────────────────────────────────────
        else if (title.startsWith(TAG_REMOVE)) {
            if (!state.isPrivileged(player.getUniqueId())) {
                GuiManager.playError(player); return;
            }
            switch (slot) {
                case 11 -> { // Алмазная руда
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_remove_dia", state});
                    player.sendMessage("§6Сколько §b💎 §6алм. руды снять? (в казне: §f"
                        + state.getTreasuryDiamondOre() + "§6):");
                }
                case 15 -> { // Незерит лом
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_remove_scrap", state});
                    player.sendMessage("§6Сколько §5🔩 §6незерит. лома снять? (в казне: §f"
                        + state.getTreasuryNetheriteScrap() + "§6):");
                }
                case 22 -> openMain(player, state);
            }
        }
    }

    // ── Вспомогательные ────────────────────────────────────────────────

    private int countOre(Player p) {
        int n = 0;
        for (var it : p.getInventory().getContents())
            if (it != null && (it.getType() == Material.DIAMOND_ORE
                || it.getType() == Material.DEEPSLATE_DIAMOND_ORE)) n += it.getAmount();
        return n;
    }

    private int countScrap(Player p) {
        int n = 0;
        for (var it : p.getInventory().getContents())
            if (it != null && it.getType() == Material.NETHERITE_SCRAP) n += it.getAmount();
        return n;
    }

    private int weeklyTax(State state) {
        return plugin.getProvinceManager().getProvincesOf(state.getId()).stream()
            .mapToInt(prov -> prov.getWeeklyTax(plugin)).sum();
    }

    private void fill(Inventory inv, ItemStack glass) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, glass);
        }
    }

    private ItemStack glass(String color) {
        ItemStack i = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(color + " ");
        i.setItemMeta(m);
        return i;
    }

    private void item(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(name);
        m.setLore(Arrays.asList(lore));
        i.setItemMeta(m);
        inv.setItem(slot, i);
    }
}
