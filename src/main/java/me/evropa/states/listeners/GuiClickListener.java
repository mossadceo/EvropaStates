package me.evropa.states.listeners;

import me.evropa.states.EvropaStates;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.managers.SeaTerritoryManager;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import me.evropa.states.utils.CurrencyUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class GuiClickListener implements Listener {

    private final EvropaStates plugin;

    public GuiClickListener(EvropaStates plugin) { this.plugin = plugin; }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        String t = e.getView().getTitle();
        if (isOurGui(t) && !t.startsWith(GuiManager.TAG_BANNER)) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        String title = e.getView().getTitle();
        if (!isOurGui(title)) return;

        // Баннер-слот (15) разрешаем класть предметы
        if (title.startsWith(GuiManager.TAG_BANNER) && e.getRawSlot() == 15) return;

        // Клики в инвентаре игрока внутри нашего GUI — разрешаем (кроме баннера)
        if (e.getRawSlot() >= e.getInventory().getSize()) return;

        e.setCancelled(true);
        if (e.getCurrentItem() == null || e.getCurrentItem().getType() == Material.AIR) return;

        int slot = e.getRawSlot();

        // ── МОРСКАЯ ТЕРРИТОРИЯ ──────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_SEA_TERRITORY)) {
            if (slot == 22) {
                SeaTerritoryBannerListener.consumePendingBanner(player.getUniqueId());
                player.closeInventory();
                return;
            }

            SeaTerritoryManager.Tier tier = switch (slot) {
                case 11 -> SeaTerritoryManager.Tier.SMALL;
                case 13 -> SeaTerritoryManager.Tier.MEDIUM;
                case 15 -> SeaTerritoryManager.Tier.LARGE;
                default -> null;
            };
            if (tier == null) return;

            Location bannerLocation = SeaTerritoryBannerListener.consumePendingBanner(player.getUniqueId());
            if (bannerLocation == null || !SeaTerritoryBannerListener.isBanner(bannerLocation.getBlock().getType())) {
                player.sendMessage("§cБаннер для морской территории не найден. Нажмите ПКМ по баннеру ещё раз.");
                GuiManager.playError(player);
                player.closeInventory();
                return;
            }

            if (plugin.getSeaTerritoryManager().createTerritoryFromBanner(player, bannerLocation.getBlock(), tier)) {
                GuiManager.playSuccess(player);
            } else {
                GuiManager.playError(player);
            }
            player.closeInventory();
            return;
        }

        // ── ГЛАВНОЕ МЕНЮ ГОСУДАРСТВА ──────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_STATE_MAIN)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null) return;
            boolean leader = state.isLeader(player.getUniqueId());
            switch (slot) {
                case 20 -> plugin.getGuiManager().openMembersMenu(player, state);
                case 22 -> plugin.getGuiManager().openProvinceListMenu(player, state);
                case 24 -> {
                    if (leader || state.isPrivileged(player.getUniqueId())
                        || state.isMayorsCanViewTreasury())
                        plugin.getGuiManager().openTreasuryGui(player, state, "check");
                    else GuiManager.playError(player);
                }
                case 29 -> {
                    if (!leader) { GuiManager.playError(player); return; }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"state_setmotd", state});
                    player.sendMessage("§6Введите MOTD (макс 96 симв.) или §7reset §6для сброса:");
                }
                case 31 -> {
                    if (!leader) { GuiManager.playError(player); return; }
                    plugin.getGuiManager().openMayorPermsMenu(player, state);
                }
                case 33 -> plugin.getGuiManager().openTopMenu(player);
                case 38 -> {
                    if (!leader) { GuiManager.playError(player); return; }
                    plugin.getGuiManager().openColorPicker(player, state);
                }
                case 40 -> {
                    if (!leader) { GuiManager.playError(player); return; }
                    plugin.getGuiManager().openBannerGui(player, state);
                }
                case 49 -> {
                    if (!leader) { GuiManager.playError(player); return; }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"state_disband_confirm", state});
                    player.sendMessage("§cВведите название государства §e" + state.getName() + " §cдля подтверждения расформирования:");
                }
            }
            return;
        }

        // ── МЕНЮ БЕЗ ГОСУДАРСТВА ─────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_NO_STATE)) {
            switch (slot) {
                case 11 -> {
                    Province province = plugin.getProvinceManager().getProvinceAt(player.getLocation());
                    if (province == null || province.getType() != Province.Type.NEUTRAL) {
                        player.sendMessage("§cВы должны стоять на нейтральной провинции.");
                        GuiManager.playError(player); return;
                    }
                    if (plugin.getStateManager().isInState(player.getUniqueId())) {
                        player.sendMessage("§cВы уже состоите в государстве.");
                        GuiManager.playError(player); return;
                    }
                    int cost = plugin.getConfig().getInt("prices.create-state", 100);
                    // Только ПРОВЕРЯЕМ баланс — списание произойдёт ПОСЛЕ ввода названия в ChatListener
                    int oreCount = 0;
                    for (var it : player.getInventory().getContents())
                        if (it != null && (it.getType() == org.bukkit.Material.DIAMOND_ORE
                            || it.getType() == org.bukkit.Material.DEEPSLATE_DIAMOND_ORE))
                            oreCount += it.getAmount();
                    if (oreCount < cost) {
                        player.sendMessage("§cНедостаточно §b💎§c. Нужно §e" + cost + "§c.");
                        GuiManager.playError(player); return;
                    }
                    plugin.getGuiManager().openStateCreationGui(player, province, cost);
                }
                case 13 -> {
                    player.closeInventory();
                    player.sendMessage("§6=== Государства ===");
                    for (State s : plugin.getStateManager().getAllStates())
                        player.sendMessage(s.getColor() + s.getName() + " §7| §f"
                            + s.getAllMembers().size() + " §7жит | §f"
                            + plugin.getProvinceManager().getProvinceCountOf(s.getId()) + " §7пров");
                }
                case 15 -> plugin.getGuiManager().openTopMenu(player);
            }
            return;
        }

        // ── УЧАСТНИКИ ────────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_MEMBERS)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (slot == e.getInventory().getSize() - 5 && state != null)
                plugin.getGuiManager().openStateMenu(player);
            return;
        }

        // ── СПИСОК ПРОВИНЦИЙ ─────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_PROVINCE_LIST)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            int page = parseProvincePage(title);

            if (slot == 45 && state != null && page > 0) {
                plugin.getGuiManager().openProvinceListMenu(player, state, page - 1);
                return;
            }
            if (slot == 53 && state != null) {
                plugin.getGuiManager().openProvinceListMenu(player, state, page + 1);
                return;
            }
            if (slot == 49) { // Назад
                if (state != null) plugin.getGuiManager().openStateMenu(player);
                return;
            }
            // Захватить провинцию
            if (slot == 47) {
                Province under = plugin.getProvinceManager().getProvinceAt(player.getLocation());
                if (under == null || under.getType() != Province.Type.NEUTRAL || state == null) {
                    GuiManager.playError(player); return;
                }
                int cost = plugin.getConfig().getInt("prices.claim-province", 30);
                if (!CurrencyUtil.takeDiamondOre(player, cost)) {
                    player.sendMessage("§cНедостаточно §b💎§c. Нужно §e" + cost + "§c.");
                    GuiManager.playError(player); return;
                }
                if (!plugin.getProvinceManager().claimProvince(under, state, null)) {
                    CurrencyUtil.giveDiamondOre(player, cost);
                    player.sendMessage("§cПровинция уже занята или недоступна. Руда возвращена.");
                    GuiManager.playError(player); return;
                }
                player.sendMessage("§aПровинция §e" + under.getName() + " §aзахвачена!");
                GuiManager.playSuccess(player);
                plugin.getGuiManager().openProvinceListMenu(player, state);
                return;
            }
            // Клик по провинции
            ItemStack clicked = e.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta()) {
                String raw = clicked.getItemMeta().getDisplayName()
                    .replaceAll("§.", "").replace("★ ", "").trim();
                Province p = plugin.getProvinceManager().getProvinceByName(raw);
                if (p != null) plugin.getGuiManager().openProvinceMenu(player, p);
            }
            return;
        }

        // ── ПРОСМОТР ПРОВИНЦИИ ───────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_PROVINCE_VIEW)) {
            String provinceName = title.substring(GuiManager.TAG_PROVINCE_VIEW.length())
                .replaceAll("§.", "").replace("🗺 ", "").trim();
            Province province = plugin.getProvinceManager().getProvinceByName(provinceName);
            State playerState = plugin.getStateManager().getStateOf(player.getUniqueId());

            if (slot == 40) { // Назад
                if (playerState != null) plugin.getGuiManager().openProvinceListMenu(player, playerState);
                else player.closeInventory();
                return;
            }
            if (province == null) return;

            switch (slot) {
                case 29 -> { // Переименовать
                    if (playerState == null || !playerState.isPrivileged(player.getUniqueId())) {
                        GuiManager.playError(player); return;
                    }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"province_rename", province});
                    player.sendMessage("§6Введите новое название провинции §e" + province.getName() + "§6:");
                }
                case 31 -> { // Назначить мэра
                    if (playerState == null || !playerState.isLeader(player.getUniqueId())) {
                        GuiManager.playError(player); return;
                    }
                    if (province.getType() == Province.Type.SEA) {
                        player.sendMessage("§cМорская провинция не может иметь мэра.");
                        GuiManager.playError(player); return;
                    }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"province_setmayor", province});
                    player.sendMessage("§6Введите ник игрока для назначения мэром провинции §e" + province.getName() + "§6:");
                }
                case 33 -> { // Захватить
                    if (playerState == null || province.getType() != Province.Type.NEUTRAL) {
                        GuiManager.playError(player); return;
                    }
                    int cost = plugin.getConfig().getInt("prices.claim-province", 30);
                    if (!CurrencyUtil.takeDiamondOre(player, cost)) {
                        player.sendMessage("§cНедостаточно §b💎§c. Нужно §e" + cost + "§c.");
                        GuiManager.playError(player); return;
                    }
                    if (!plugin.getProvinceManager().claimProvince(province, playerState, null)) {
                        CurrencyUtil.giveDiamondOre(player, cost);
                        player.sendMessage("§cПровинция уже занята или недоступна. Руда возвращена.");
                        GuiManager.playError(player); return;
                    }
                    player.sendMessage("§aПровинция §e" + province.getName() + " §aзахвачена!");
                    GuiManager.playSuccess(player);
                    player.closeInventory();
                }
                case 35 -> { // Освободить
                    if (playerState == null || !playerState.isLeader(player.getUniqueId())) {
                        GuiManager.playError(player); return;
                    }
                    boolean sea = province.getType() == Province.Type.SEA;
                    plugin.getProvinceManager().releaseProvince(province);
                    player.sendMessage(sea
                        ? "§aМорская провинция §e" + province.getName() + " §aудалена."
                        : "§aПровинция §e" + province.getName() + " §aосвобождена.");
                    GuiManager.playSuccess(player);
                    plugin.getGuiManager().openProvinceListMenu(player, playerState);
                }
            }
            return;
        }

        // ── КАЗНА ────────────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_TREASURY)) {
            String stateName = title.substring(GuiManager.TAG_TREASURY.length())
                .replaceAll("§.", "").replace("💎 Казна ", "").trim();
            State state = plugin.getStateManager().getStateByName(stateName);
            if (state == null) return;
            boolean priv = state.isPrivileged(player.getUniqueId());

            switch (slot) {
                case 29 -> { // Пополнить алмазами
                    player.closeInventory();
                    int haveOre = countInv(player, Material.DIAMOND_ORE)
                        + countInv(player, Material.DEEPSLATE_DIAMOND_ORE);
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_add_dia", state});
                    player.sendMessage("§6Сколько §b💎 §6положить в казну? (в инвентаре: §f" + haveOre + "§6)");
                }
                case 31 -> { // Пополнить незер ломом
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_add_scrap", state});
                    player.sendMessage("§6Сколько §5🔩 §6положить в казну? (в инвентаре: "
                        + countInv(player, Material.NETHERITE_SCRAP) + ")");
                }
                case 33 -> { // Снять алмазы
                    if (!priv) { GuiManager.playError(player); return; }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_remove_dia", state});
                    player.sendMessage("§6Сколько §b💎 §6снять из казны? (в казне: "
                        + state.getTreasuryDiamondOre() + ")");
                }
                case 35 -> { // Снять незер лом
                    if (!priv) { GuiManager.playError(player); return; }
                    player.closeInventory();
                    ChatListener.awaitingInput.put(player.getUniqueId(),
                        new Object[]{"treasury_remove_scrap", state});
                    player.sendMessage("§6Сколько §5🔩 §6снять из казны? (в казне: "
                        + state.getTreasuryNetheriteScrap() + ")");
                }
                case 40 -> plugin.getGuiManager().openStateMenu(player);
            }
            return;
        }

        // ── ПРАВА МЭРОВ ──────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_MAYOR_PERMS)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null || !state.isLeader(player.getUniqueId())) {
                GuiManager.playError(player); return;
            }
            switch (slot) {
                case 10 -> state.setMayorsCanSetMotd(!state.isMayorsCanSetMotd());
                case 11 -> state.setMayorsCanInviteKick(!state.isMayorsCanInviteKick());
                case 12 -> state.setMayorsCanRename(!state.isMayorsCanRename());
                case 13 -> state.setMayorsCanViewTreasury(!state.isMayorsCanViewTreasury());
                case 14 -> state.setMayorsCanSetBanner(!state.isMayorsCanSetBanner());
                case 15 -> state.setMayorsCanClaim(!state.isMayorsCanClaim());
                case 16 -> state.setMayorsCanDelete(!state.isMayorsCanDelete());
                case 22 -> { plugin.getGuiManager().openStateMenu(player); return; }
                default -> { return; }
            }
            plugin.getStateManager().saveState(state);
            GuiManager.playSuccess(player);
            plugin.getGuiManager().openMayorPermsMenu(player, state);
            return;
        }

        // ── ТОП ──────────────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_TOP)) {
            if (title.contains("🏆 Топ:")) {
                if (slot == 49) plugin.getGuiManager().openTopMenu(player);
            } else {
                switch (slot) {
                    case 11 -> plugin.getGuiManager().openTopList(player, "members");
                    case 13 -> plugin.getGuiManager().openTopList(player, "provinces");
                    case 15 -> plugin.getGuiManager().openTopList(player, "balance");
                }
            }
            return;
        }

        // ── ВЫБОР ЦВЕТА ──────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_COLOR_PICK)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null || !state.isLeader(player.getUniqueId())) {
                GuiManager.playError(player); return;
            }
            if (slot == 49) { plugin.getGuiManager().openStateMenu(player); return; }

            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta()) return;
            String colorName = clicked.getItemMeta().getDisplayName().replaceAll("§.", "").trim();
            try {
                org.bukkit.ChatColor color = org.bukkit.ChatColor.valueOf(colorName.toUpperCase());
                state.setColor(color);
                plugin.getStateManager().saveState(state);
                plugin.getBlueMap().updateAllProvinces(state);
                // Обновляем префикс у всех онлайн-участников
                for (java.util.UUID memberUuid : state.getAllMembers()) {
                    var onlinePlayer = plugin.getServer().getPlayer(memberUuid);
                    if (onlinePlayer != null)
                        plugin.getLuckPerms().updatePlayer(memberUuid, state);
                }
                player.sendMessage("§aЦвет государства изменён на " + color + color.name() + "§a.");
                GuiManager.playSuccess(player);
                plugin.getGuiManager().openStateMenu(player);
            } catch (Exception ex) {
                GuiManager.playError(player);
            }
            return;
        }

        // ── БАННЕР ───────────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_BANNER)) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null || !state.isLeader(player.getUniqueId())) {
                GuiManager.playError(player); return;
            }
            if (slot == 22) { plugin.getGuiManager().openStateMenu(player); return; }
            if (slot == 13) { // Установить баннер из слота 15
                ItemStack banner = e.getInventory().getItem(15);
                if (banner == null || !banner.getType().name().contains("BANNER")) {
                    player.sendMessage("§cПоместите баннер в слот справа.");
                    GuiManager.playError(player); return;
                }
                // Сохраняем баннер в State
                state.setBannerItem(banner.clone());
                plugin.getStateManager().saveState(state);
                player.sendMessage("§aБаннер государства установлен!");
                GuiManager.playSuccess(player);
                player.closeInventory();
            }
            return;
        }

        // ── ADMIN ────────────────────────────────────────────────────────
        if (title.startsWith(GuiManager.TAG_ADMIN)) {
            if (title.contains("Admin: ")) {
                handleAdminSectionClick(player, title, slot, e.getCurrentItem());
            } else {
                handleAdminMainClick(player, slot, e.getCurrentItem(), title);
            }
            return;
        }
    }

    private boolean isOurGui(String title) {
        return title.startsWith(GuiManager.TAG_STATE_MAIN)
            || title.startsWith(GuiManager.TAG_NO_STATE)
            || title.startsWith(GuiManager.TAG_MEMBERS)
            || title.startsWith(GuiManager.TAG_PROVINCE_LIST)
            || title.startsWith(GuiManager.TAG_PROVINCE_VIEW)
            || title.startsWith(GuiManager.TAG_TREASURY)
            || title.startsWith(GuiManager.TAG_MAYOR_PERMS)
            || title.startsWith(GuiManager.TAG_TOP)
            || title.startsWith(GuiManager.TAG_COLOR_PICK)
            || title.startsWith(GuiManager.TAG_BANNER)
            || title.startsWith(GuiManager.TAG_SEA_TERRITORY)
            || title.startsWith(GuiManager.TAG_ADMIN);
    }

    private int countInv(Player player, Material mat) {
        int n = 0;
        for (var it : player.getInventory().getContents())
            if (it != null && it.getType() == mat) n += it.getAmount();
        return n;
    }

    private int parseProvincePage(String title) {
        int marker = title.lastIndexOf("§8#");
        if (marker < 0) return 0;
        int slash = title.indexOf('/', marker);
        if (slash < 0) return 0;
        try {
            return Integer.parseInt(title.substring(marker + 3, slash));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static final int[] ADMIN_PAGE_SLOTS = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    private void handleAdminMainClick(Player player, int slot, ItemStack clicked, String title) {
        if (title.contains("Admin States")) {
            handleAdminStateListClick(player, title, slot, clicked);
            return;
        }
        if (title.contains("Admin Provinces")) {
            handleAdminProvinceListClick(player, title, slot, clicked);
            return;
        }
        if (title.contains("Admin Sea")) {
            handleAdminSeaListClick(player, title, slot, clicked);
            return;
        }
        if (title.contains("Admin Members")) {
            handleAdminMemberListClick(player, title, slot, clicked);
            return;
        }
        if (title.contains("State Detail")) {
            handleAdminStateDetailClick(player, slot, clicked);
            return;
        }
        if (title.contains("Province Detail")) {
            handleAdminProvinceDetailClick(player, slot, clicked);
            return;
        }
        switch (slot) {
            case 10 -> openAdminSection(player, "states");
            case 12 -> openAdminSection(player, "provinces");
            case 14 -> openAdminSection(player, "members");
            case 16 -> openAdminSection(player, "economy");
            case 28 -> openAdminSeaList(player, 0);
            case 30 -> runAdminCommand(player, "statesadmin sync");
            case 32 -> runAdminCommand(player, "statesadmin help");
            case 49 -> runAdminCommand(player, "statesadmin statestats");
            default -> { }
        }
    }

    private void handleAdminSectionClick(Player player, String title, int slot, ItemStack clicked) {
        if (slot == 49) {
            runAdminCommand(player, "statesadmin");
            return;
        }
        String section = title.substring(title.indexOf("Admin: ") + "Admin: ".length())
            .replaceAll("§.", "").trim().toLowerCase();
        switch (section) {
            case "states" -> {
                switch (slot) {
                    case 10 -> openAdminStateList(player, 0);
                    case 12 -> runAdminCommand(player, "statesadmin statestats");
                    case 14 -> runAdminCommand(player, "statesadmin help states");
                    case 16 -> {
                        player.closeInventory();
                        player.sendMessage("§eСоздание через GUI: §f/statesadmin createstate <название> <цвет> [игрок|none]");
                    }
                    default -> { }
                }
            }
            case "provinces" -> {
                switch (slot) {
                    case 10 -> openAdminProvinceList(player, "all", 0);
                    case 11 -> openAdminProvinceList(player, "owned", 0);
                    case 12 -> openAdminProvinceList(player, "neutral", 0);
                    case 13 -> openAdminSeaList(player, 0);
                    case 14 -> runAdminCommand(player, "statesadmin sync");
                    case 15 -> runAdminCommand(player, "statesadmin evmcsync");
                    case 16 -> runAdminCommand(player, "statesadmin help provinces");
                    default -> { }
                }
            }
            case "members" -> {
                if (slot == 10) openAdminMemberList(player, 0);
                if (slot == 12) runAdminCommand(player, "statesadmin help members");
            }
            case "economy" -> {
                switch (slot) {
                    case 10 -> runAdminCommand(player, "statesadmin statestats");
                    case 12 -> runAdminCommand(player, "statesadmin help economy");
                    case 14 -> {
                        player.closeInventory();
                        player.sendMessage("§eЭкономика через GUI: выберите государство в списке и используйте кнопки казны.");
                    }
                    default -> { }
                }
            }
            default -> { }
        }
    }

    private void handleAdminStateListClick(Player player, String title, int slot, ItemStack clicked) {
        int page = parseAdminPage(title);
        if (slot == 45) openAdminStateList(player, page - 1);
        else if (slot == 49) openAdminSection(player, "states");
        else if (slot == 53) openAdminStateList(player, page + 1);
        else {
            State state = plugin.getStateManager().getState(extractAdminId(clicked));
            if (state != null) openAdminStateDetail(player, state);
        }
    }

    private void handleAdminProvinceListClick(Player player, String title, int slot, ItemStack clicked) {
        int page = parseAdminPage(title);
        String filter = title.contains("owned") ? "owned" : title.contains("neutral") ? "neutral" : "all";
        if (slot == 45) openAdminProvinceList(player, filter, page - 1);
        else if (slot == 49) openAdminSection(player, "provinces");
        else if (slot == 53) openAdminProvinceList(player, filter, page + 1);
        else {
            Province province = plugin.getProvinceManager().getProvince(extractAdminId(clicked));
            if (province != null) openAdminProvinceDetail(player, province);
        }
    }

    private void handleAdminSeaListClick(Player player, String title, int slot, ItemStack clicked) {
        int page = parseAdminPage(title);
        if (slot == 45) openAdminSeaList(player, page - 1);
        else if (slot == 49) openAdminSection(player, "provinces");
        else if (slot == 53) openAdminSeaList(player, page + 1);
        else {
            Province province = plugin.getProvinceManager().getProvinceByRegion(extractAdminId(clicked));
            if (province != null) openAdminProvinceDetail(player, province);
        }
    }

    private void handleAdminMemberListClick(Player player, String title, int slot, ItemStack clicked) {
        int page = parseAdminPage(title);
        if (slot == 45) openAdminMemberList(player, page - 1);
        else if (slot == 49) openAdminSection(player, "members");
        else if (slot == 53) openAdminMemberList(player, page + 1);
        else {
            State state = plugin.getStateManager().getState(extractAdminId(clicked));
            if (state != null) openAdminStateDetail(player, state);
        }
    }

    private void handleAdminStateDetailClick(Player player, int slot, ItemStack clicked) {
        State state = plugin.getStateManager().getState(extractAdminId(clicked));
        if (state == null) return;
        switch (slot) {
            case 10 -> runAdminCommand(player, "statesadmin stateinfo " + state.getName());
            case 12 -> openAdminProvinceList(player, state.getId(), 0);
            case 14 -> runAdminCommand(player, "statesadmin listmembers " + state.getName());
            case 16 -> runAdminCommand(player, "statesadmin help states");
            case 28 -> runAdminCommand(player, "statesadmin collecttax " + state.getName());
            case 30 -> {
                player.closeInventory();
                player.sendMessage("§eКазна: §f/statesadmin give|take " + state.getName() + " <diamond|netherite> <сумма>");
            }
            case 32 -> {
                player.closeInventory();
                player.sendMessage("§eРедактирование: §f/statesadmin renamestate|setcolor|setmotd|setleader|setdeputy " + state.getName() + " ...");
            }
            case 49 -> openAdminStateList(player, 0);
            default -> { }
        }
    }

    private void handleAdminProvinceDetailClick(Player player, int slot, ItemStack clicked) {
        Province province = plugin.getProvinceManager().getProvince(extractAdminId(clicked));
        if (province == null) return;
        switch (slot) {
            case 10 -> runAdminCommand(player, "statesadmin provinceinfo " + province.getName());
            case 12 -> runAdminCommand(player, "statesadmin evmcdetail " + province.getName());
            case 14 -> {
                if (province.getType() == Province.Type.SEA) {
                    runAdminCommand(player, "statesadmin release " + province.getName());
                } else {
                    runAdminCommand(player, "statesadmin release " + province.getName());
                }
            }
            case 16 -> {
                player.closeInventory();
                player.sendMessage("§eРедактирование провинции: §f/statesadmin rename|claim|setmayor|setcapital|settype " + province.getName() + " ...");
            }
            case 28 -> {
                State state = province.getStateId() != null ? plugin.getStateManager().getState(province.getStateId()) : null;
                if (state != null) openAdminStateDetail(player, state);
            }
            case 49 -> openAdminProvinceList(player, "all", 0);
            default -> { }
        }
    }

    private void openAdminStateList(Player player, int page) {
        List<State> states = new ArrayList<>(plugin.getStateManager().getAllStates());
        states.sort(Comparator.comparing(State::getName, String.CASE_INSENSITIVE_ORDER));
        Inventory inv = pagedAdminInventory("Admin States", page, states.size());
        int safePage = clampPage(page, states.size());
        int start = safePage * ADMIN_PAGE_SLOTS.length;
        int end = Math.min(states.size(), start + ADMIN_PAGE_SLOTS.length);
        for (int i = start; i < end; i++) {
            State state = states.get(i);
            int provinces = plugin.getProvinceManager().getProvinceCountOf(state.getId());
            ItemStack item = adminItem(Material.WRITTEN_BOOK,
                state.getColor() + state.getName(),
                "§7Участников: §f" + state.getAllMembers().size(),
                "§7Провинций: §f" + provinces,
                "§7Казна: §b" + state.getTreasuryDiamondOre() + " АР §7/ §5" + state.getTreasuryNetheriteScrap() + " лом",
                "",
                "§eНажмите для подробного управления");
            setAdminId(item, state.getId());
            inv.setItem(ADMIN_PAGE_SLOTS[i - start], item);
        }
        addAdminPager(inv, safePage, states.size());
        player.openInventory(inv);
    }

    private void openAdminStateDetail(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 54,
            GuiManager.TAG_ADMIN + "§4⚙ §cState Detail: " + state.getName());
        fill(inv, pane());
        setAdminId(setItem(inv, 10, Material.BOOK, "§6Информация", "§e/statesadmin stateinfo " + state.getName()), state.getId());
        setAdminId(setItem(inv, 12, Material.GRASS_BLOCK, "§aПровинции государства",
            "§7Всего: §f" + plugin.getProvinceManager().getProvinceCountOf(state.getId()),
            "§eОткрыть список"), state.getId());
        setAdminId(setItem(inv, 14, Material.PLAYER_HEAD, "§bУчастники",
            "§7Всего: §f" + state.getAllMembers().size(),
            "§e/statesadmin listmembers " + state.getName()), state.getId());
        setAdminId(setItem(inv, 16, Material.COMMAND_BLOCK, "§7Команды редактирования",
            "§7Переименование, цвет, MOTD, глава, замы",
            "§eНажмите для подсказки"), state.getId());
        setAdminId(setItem(inv, 28, Material.GOLD_NUGGET, "§6Собрать налог",
            "§e/statesadmin collecttax " + state.getName()), state.getId());
        setAdminId(setItem(inv, 30, Material.GOLD_BLOCK, "§6Казна",
            "§7Выдать/снять ресурсы",
            "§eНажмите для формата команды"), state.getId());
        setAdminId(setItem(inv, 32, Material.BARRIER, "§cУдаление государства",
            "§7Через подтверждение:",
            "§e/statesadmin deletestate " + state.getName()), state.getId());
        item(inv, 49, Material.ARROW, "§7← К списку", "§7Вернуться");
        player.openInventory(inv);
    }

    private void openAdminProvinceList(Player player, String filter, int page) {
        List<Province> provinces = new ArrayList<>(plugin.getProvinceManager().getAllProvinces());
        if ("owned".equals(filter)) {
            provinces.removeIf(p -> p.getStateId() == null);
        } else if ("neutral".equals(filter)) {
            provinces.removeIf(p -> p.getStateId() != null);
        } else if (!"all".equals(filter)) {
            provinces.removeIf(p -> !filter.equals(p.getStateId()));
        }
        provinces.sort(Comparator.comparing(Province::getName, String.CASE_INSENSITIVE_ORDER));
        Inventory inv = pagedAdminInventory("Admin Provinces: " + filter, page, provinces.size());
        int safePage = clampPage(page, provinces.size());
        int start = safePage * ADMIN_PAGE_SLOTS.length;
        int end = Math.min(provinces.size(), start + ADMIN_PAGE_SLOTS.length);
        for (int i = start; i < end; i++) {
            Province province = provinces.get(i);
            State state = province.getStateId() != null ? plugin.getStateManager().getState(province.getStateId()) : null;
            ItemStack item = adminItem(province.getType() == Province.Type.SEA ? Material.BLUE_WOOL : Material.GRASS_BLOCK,
                "§a" + province.getName(),
                "§7Тип: §f" + province.getType(),
                state != null ? "§7Государство: " + state.getColor() + state.getName() : "§7Государство: §fнет",
                "§7Колония: " + (plugin.getProvinceManager().isColony(province) ? "§cда" : "§aнет"),
                "§7Налог/нед: §c" + province.getWeeklyTax(plugin) + " АР",
                "",
                "§eНажмите для управления");
            setAdminId(item, province.getId());
            inv.setItem(ADMIN_PAGE_SLOTS[i - start], item);
        }
        addAdminPager(inv, safePage, provinces.size());
        player.openInventory(inv);
    }

    private void openAdminProvinceDetail(Player player, Province province) {
        State state = province.getStateId() != null ? plugin.getStateManager().getState(province.getStateId()) : null;
        Inventory inv = Bukkit.createInventory(null, 54,
            GuiManager.TAG_ADMIN + "§4⚙ §cProvince Detail: " + province.getName());
        fill(inv, pane());
        setAdminId(setItem(inv, 10, Material.BOOK, "§6Информация", "§e/statesadmin provinceinfo " + province.getName()), province.getId());
        setAdminId(setItem(inv, 12, Material.MAP, "§9BlueMap Detail", "§e/statesadmin evmcdetail " + province.getName()), province.getId());
        setAdminId(setItem(inv, 14, Material.BARRIER,
            province.getType() == Province.Type.SEA ? "§cРасформировать" : "§cОсвободить",
            "§7Через admin-команду release"), province.getId());
        setAdminId(setItem(inv, 16, Material.COMMAND_BLOCK, "§7Команды редактирования",
            "§7rename, claim, setmayor, setcapital, settype",
            "§eНажмите для подсказки"), province.getId());
        if (state != null) {
            setAdminId(setItem(inv, 28, Material.WRITTEN_BOOK, "§6Открыть государство",
                state.getColor() + state.getName()), province.getId());
        }
        item(inv, 49, Material.ARROW, "§7← К списку", "§7Вернуться");
        player.openInventory(inv);
    }

    private void openAdminSeaList(Player player, int page) {
        List<Province> provinces = plugin.getSeaTerritoryManager().getAllTerritories().stream()
            .map(t -> plugin.getProvinceManager().getProvinceByRegion(t.getRegionName()))
            .filter(Objects::nonNull)
            .sorted(Comparator.comparing(Province::getName, String.CASE_INSENSITIVE_ORDER))
            .toList();
        Inventory inv = pagedAdminInventory("Admin Sea", page, provinces.size());
        int safePage = clampPage(page, provinces.size());
        int start = safePage * ADMIN_PAGE_SLOTS.length;
        int end = Math.min(provinces.size(), start + ADMIN_PAGE_SLOTS.length);
        for (int i = start; i < end; i++) {
            Province province = provinces.get(i);
            ItemStack item = adminItem(Material.BLUE_WOOL,
                "§9" + province.getName(),
                "§7Регион: §f" + province.getRegionName(),
                "§7Налог/нед: §c" + province.getWeeklyTax(plugin) + " АР",
                "",
                "§eНажмите для управления");
            setAdminId(item, province.getRegionName());
            inv.setItem(ADMIN_PAGE_SLOTS[i - start], item);
        }
        addAdminPager(inv, safePage, provinces.size());
        player.openInventory(inv);
    }

    private void openAdminMemberList(Player player, int page) {
        List<State> states = new ArrayList<>(plugin.getStateManager().getAllStates());
        states.sort(Comparator.comparingInt((State s) -> s.getAllMembers().size()).reversed());
        Inventory inv = pagedAdminInventory("Admin Members", page, states.size());
        int safePage = clampPage(page, states.size());
        int start = safePage * ADMIN_PAGE_SLOTS.length;
        int end = Math.min(states.size(), start + ADMIN_PAGE_SLOTS.length);
        for (int i = start; i < end; i++) {
            State state = states.get(i);
            ItemStack item = adminItem(Material.PLAYER_HEAD,
                state.getColor() + state.getName(),
                "§7Глава: §f" + Bukkit.getOfflinePlayer(state.getLeader()).getName(),
                "§7Замы: §f" + state.getDeputies().size(),
                "§7Жители: §f" + state.getMembers().size(),
                "",
                "§eНажмите для карточки государства");
            setAdminId(item, state.getId());
            inv.setItem(ADMIN_PAGE_SLOTS[i - start], item);
        }
        addAdminPager(inv, safePage, states.size());
        player.openInventory(inv);
    }

    private Inventory pagedAdminInventory(String label, int page, int totalItems) {
        int safePage = clampPage(page, totalItems);
        int totalPages = totalPages(totalItems);
        Inventory inv = Bukkit.createInventory(null, 54,
            GuiManager.TAG_ADMIN + "§4⚙ §c" + label + " §8#" + safePage + "/" + totalPages);
        fill(inv, pane());
        return inv;
    }

    private void addAdminPager(Inventory inv, int page, int totalItems) {
        int totalPages = totalPages(totalItems);
        if (page > 0) item(inv, 45, Material.ARROW, "§7← Предыдущая", "§7Страница " + page);
        item(inv, 49, Material.ARROW, "§7← Назад", "§7Вернуться");
        if (page < totalPages - 1) item(inv, 53, Material.ARROW, "§aСледующая →", "§7Страница " + (page + 2));
    }

    private int totalPages(int totalItems) {
        return Math.max(1, (int) Math.ceil(totalItems / (double) ADMIN_PAGE_SLOTS.length));
    }

    private int clampPage(int page, int totalItems) {
        return Math.max(0, Math.min(page, totalPages(totalItems) - 1));
    }

    private int parseAdminPage(String title) {
        return parseProvincePage(title);
    }

    private String extractAdminId(ItemStack item) {
        if (item == null || !item.hasItemMeta() || item.getItemMeta().getLore() == null) return null;
        for (String line : item.getItemMeta().getLore()) {
            if (line.startsWith("§8id:")) return line.substring("§8id:".length());
        }
        return null;
    }

    private void setAdminId(ItemStack item, String id) {
        if (item == null || id == null) return;
        ItemMeta meta = item.getItemMeta();
        List<String> lore = meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("§8id:" + id);
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    private ItemStack setItem(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack item = adminItem(mat, name, lore);
        inv.setItem(slot, item);
        return item;
    }

    private ItemStack adminItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(new ArrayList<>(Arrays.asList(lore)));
        item.setItemMeta(meta);
        return item;
    }

    private void runAdminCommand(Player player, String command) {
        player.closeInventory();
        player.performCommand(command);
    }

    private void openAdminSection(Player player, String section) {
        Inventory inv = Bukkit.createInventory(null, 54,
            GuiManager.TAG_ADMIN + "§4⚙ §cAdmin: " + section);
        fill(inv, pane());
        switch (section) {
            case "states" -> {
                item(inv, 10, Material.WRITTEN_BOOK, "§6Список государств", "§e/statesadmin liststates");
                item(inv, 12, Material.MAP, "§eСтатистика", "§e/statesadmin statestats");
                item(inv, 14, Material.BOOK, "§7Помощь", "§e/statesadmin help states");
                item(inv, 16, Material.EMERALD_BLOCK, "§aСоздать государство", "§7Формат команды будет показан в чате");
            }
            case "provinces" -> {
                item(inv, 10, Material.GRASS_BLOCK, "§aВсе провинции", "§7Открыть inventory список");
                item(inv, 11, Material.LIME_WOOL, "§aЗанятые провинции", "§7Открыть inventory список");
                item(inv, 12, Material.GRAY_WOOL, "§7Нейтральные провинции", "§7Открыть inventory список");
                item(inv, 13, Material.BLUE_WOOL, "§9Морские территории", "§7Открыть inventory список");
                item(inv, 14, Material.CLOCK, "§eСинхронизация BMMarker", "§e/statesadmin sync");
                item(inv, 15, Material.MAP, "§bОбновить EVMC detail", "§e/statesadmin evmcsync");
                item(inv, 16, Material.BOOK, "§7Помощь", "§e/statesadmin help provinces");
            }
            case "members" -> {
                item(inv, 10, Material.PLAYER_HEAD, "§bГосударства и участники", "§7Открыть inventory список");
                item(inv, 12, Material.BOOK, "§7Помощь по участникам", "§e/statesadmin help members");
            }
            case "economy" -> {
                item(inv, 10, Material.GOLD_BLOCK, "§6Статистика экономики", "§e/statesadmin statestats");
                item(inv, 12, Material.BOOK, "§7Помощь по экономике", "§e/statesadmin help economy");
                item(inv, 14, Material.DIAMOND_ORE, "§bОперации казны", "§7Выберите государство в списке для управления");
            }
            default -> item(inv, 22, Material.BARRIER, "§cНеизвестный раздел");
        }
        item(inv, 49, Material.ARROW, "§7← Назад", "§7Вернуться в админ-панель");
        player.openInventory(inv);
    }

    private void fill(Inventory inv, ItemStack item) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, item);
        }
    }

    private ItemStack pane() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(" ");
        item.setItemMeta(meta);
        return item;
    }

    private void item(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        inv.setItem(slot, item);
    }
}
