package me.evropa.states.gui;

import me.evropa.states.EvropaStates;
import me.evropa.states.listeners.ChatListener;
import me.evropa.states.models.Province;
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

public class StateCreateGui implements Listener {

    public static final String TAG = "§0§1§C§R";
    private final EvropaStates plugin;

    public StateCreateGui(EvropaStates plugin) { this.plugin = plugin; }

    public void open(Player player) {
        Province province = plugin.getProvinceManager().getProvinceAt(player.getLocation());

        if (province == null || province.getType() != Province.Type.NEUTRAL) {
            player.sendMessage("§cВы должны стоять на нейтральной провинции для создания государства.");
            GuiManager.playError(player);
            return;
        }
        if (plugin.getStateManager().isInState(player.getUniqueId())) {
            player.sendMessage("§cВы уже состоите в государстве.");
            GuiManager.playError(player);
            return;
        }

        int cost = plugin.getConfig().getInt("prices.create-state", 100);
        Inventory inv = Bukkit.createInventory(null, 27, TAG + "§6⚑ Создание государства");

        ItemStack gray = pane("§8");
        for (int i = 0; i < 27; i++) inv.setItem(i, gray);

        item(inv, 11, Material.NETHER_STAR, "§e✦ Создать государство",
            "§7Нейтральная провинция: §f" + province.getName(),
            "§7Она станет столицей государства",
            "",
            "§7Стоимость: §b" + cost + " §b💎 §7(алмазная руда)",
            "§7В инвентаре: §f" + countOre(player) + " §b💎",
            "",
            "§7Для создания нажмите §a✔ Подтвердить");

        item(inv, 13, Material.LIME_CONCRETE, "§a✔ Подтвердить",
            "§7Ввести название и создать государство",
            "", "§eНажмите для продолжения");

        item(inv, 15, Material.RED_CONCRETE, "§c✖ Отмена",
            "§7Закрыть без создания");

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (!e.getView().getTitle().startsWith(TAG)) return;
        e.setCancelled(true);
        if (e.getCurrentItem() == null) return;

        int slot = e.getRawSlot();

        if (slot == 13) { // Подтвердить — сначала спрашиваем название, потом списываем
            Province province = plugin.getProvinceManager().getProvinceAt(player.getLocation());
            if (province == null || province.getType() != Province.Type.NEUTRAL) {
                player.sendMessage("§cПровинция под вами уже занята или не существует.");
                GuiManager.playError(player);
                player.closeInventory();
                return;
            }
            int cost = plugin.getConfig().getInt("prices.create-state", 100);
            if (countOre(player) < cost) {
                player.sendMessage("§cНедостаточно §b💎§c. Нужно §e" + cost + "§c.");
                GuiManager.playError(player);
                player.closeInventory();
                return;
            }
            player.closeInventory();
            // Передаём и провинцию и стоимость — списание произойдёт в ChatListener после ввода названия
            ChatListener.awaitingInput.put(player.getUniqueId(), new Object[]{"state_create", province, cost});
            player.sendMessage("§8§m                                        ");
            player.sendMessage("§6  ⚑ Создание государства");
            player.sendMessage("§7  Столица: §f" + province.getName());
            player.sendMessage("§7  Стоимость: §b" + cost + " §b💎");
            player.sendMessage("§7  Введите название государства в чат:");
            player.sendMessage("§8§m                                        ");
        }

        if (slot == 15) {
            player.closeInventory();
            player.sendMessage("§7Создание государства отменено.");
        }
    }

    private int countOre(Player player) {
        int n = 0;
        for (var it : player.getInventory().getContents())
            if (it != null && (it.getType() == org.bukkit.Material.DIAMOND_ORE
                || it.getType() == org.bukkit.Material.DEEPSLATE_DIAMOND_ORE))
                n += it.getAmount();
        return n;
    }

    private void item(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(name);
        m.setLore(Arrays.asList(lore));
        i.setItemMeta(m);
        inv.setItem(slot, i);
    }

    private ItemStack pane(String color) {
        ItemStack i = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(color);
        i.setItemMeta(m);
        return i;
    }
}
