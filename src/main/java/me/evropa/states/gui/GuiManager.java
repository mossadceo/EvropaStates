package me.evropa.states.gui;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

public class GuiManager {

    private final EvropaStates plugin;

    public static final String TAG_STATE_MAIN    = "§0§1§s";
    public static final String TAG_NO_STATE      = "§0§1§n";
    public static final String TAG_MEMBERS       = "§0§1§m";
    public static final String TAG_PROVINCE_LIST = "§0§1§l";
    public static final String TAG_PROVINCE_VIEW = "§0§1§v";
    public static final String TAG_TREASURY      = "§0§1§t";
    public static final String TAG_MAYOR_PERMS   = "§0§1§p";
    public static final String TAG_TOP           = "§0§1§o";
    public static final String TAG_COLOR_PICK    = "§0§1§c";
    public static final String TAG_BANNER        = "§0§1§b";
    public static final String TAG_ADMIN         = "§0§1§a";
    public static final String TAG_SEA_TERRITORY = "§0§1§w";

    private static final int[] PROVINCE_PAGE_SLOTS = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    public GuiManager(EvropaStates plugin) { this.plugin = plugin; }

    // ===================================================================
    // ГЛАВНОЕ МЕНЮ ГОСУДАРСТВА
    // ===================================================================
    public void openStateMenu(Player player) {
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { openNoStateMenu(player); return; }

        Inventory inv = Bukkit.createInventory(null, 54,
            TAG_STATE_MAIN + state.getColor() + "⚑ " + state.getName());
        fill(inv, glass(state));

        boolean leader = state.isLeader(player.getUniqueId());
        boolean priv   = state.isPrivileged(player.getUniqueId());

        // Участники
        skull(inv, 20, state.getLeader(), "§b✦ Участники",
            "§7Всего: §f" + state.getAllMembers().size(),
            "§7Глава: §e" + name(state.getLeader()),
            "§7Замы: §f" + state.getDeputies().size(),
            "", "§eНажмите для просмотра");

        // Провинции
        int provCount = plugin.getProvinceManager().getProvinceCountOf(state.getId());
        String cap = state.getCapitalProvinceId() != null
            && plugin.getProvinceManager().getProvince(state.getCapitalProvinceId()) != null
            ? plugin.getProvinceManager().getProvince(state.getCapitalProvinceId()).getName() : "§cНе задана";
        item(inv, 22, Material.GRASS_BLOCK, "§a✦ Провинции",
            "§7Захвачено: §f" + provCount,
            "§7Столица: §e" + cap,
            "", "§eНажмите для просмотра");

        // Казна
        item(inv, 24, Material.GOLD_BLOCK, "§6✦ Казна",
            "§b💎 §f" + state.getTreasuryDiamondOre() + "  §5🔩 §f" + state.getTreasuryNetheriteScrap(),
            "§7Налог/нед: §c" + weeklyTax(state.getId()) + " §b💎",
            "", priv || state.isMayorsCanViewTreasury()
                ? "§eНажмите для управления" : "§7Нет доступа");

        // MOTD
        item(inv, 29, Material.WRITABLE_BOOK, "§d✦ MOTD",
            state.getMotd().isEmpty() ? "§7Не задан" : "§f" + state.getMotd(),
            "", leader ? "§eНажмите для изменения" : "§7Только глава");

        // Права мэров
        item(inv, 31, Material.COMMAND_BLOCK, "§c✦ Права мэров",
            "§7Настройка прав мэров провинций",
            "", leader ? "§eНажмите для настройки" : "§7Только глава");

        // Топ
        item(inv, 33, Material.PAPER, "§e✦ Топ государств",
            "§7Рейтинг по участникам, провинциям, казне",
            "", "§eНажмите для просмотра");

        // Цвет (только глава)
        if (leader) {
            item(inv, 38, Material.LIME_DYE, "§a✦ Сменить цвет",
                "§7Цвет государства: " + state.getColor() + "●",
                "", "§eНажмите для выбора");
        }

        // Баннер (только глава)
        if (leader) {
            ItemStack bannerPreview = bannerPreview(state);
            ItemMeta bannerMeta = bannerPreview.getItemMeta();
            bannerMeta.setDisplayName("§f✦ Баннер государства");
            bannerMeta.setLore(Arrays.asList(
                "§7Установить баннер государства",
                "", "§eНажмите для настройки"
            ));
            bannerPreview.setItemMeta(bannerMeta);
            inv.setItem(40, bannerPreview);
        }

        // Расформировать
        if (leader) {
            item(inv, 49, Material.BARRIER, "§4✖ Расформировать",
                "§cУдалить государство навсегда",
                "", "§cНажмите для подтверждения");
        }

        player.openInventory(inv);
    }

    // ===================================================================
    // МЕНЮ БЕЗ ГОСУДАРСТВА
    // ===================================================================
    public void openNoStateMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, TAG_NO_STATE + "§6⚑ Государства EVROPA");
        fill(inv, gray());

        item(inv, 11, Material.NETHER_STAR, "§a✦ Создать государство",
            "§7Требования:",
            "§7• Стоять на нейтральной провинции",
            "§7• §b" + plugin.getConfig().getInt("prices.create-state", 100) + " §b💎 §7алмазной руды",
            "", "§eНажмите для создания");

        item(inv, 13, Material.BOOK, "§b✦ Список государств",
            "§7Все государства сервера",
            "", "§eНажмите для просмотра");

        item(inv, 15, Material.GOLDEN_SWORD, "§e✦ Топ государств",
            "§7По участникам, провинциям, казне",
            "", "§eНажмите для просмотра");

        player.openInventory(inv);
    }

    // ===================================================================
    // МЕНЮ УЧАСТНИКОВ
    // ===================================================================
    public void openMembersMenu(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 54,
            TAG_MEMBERS + state.getColor() + "👥 " + state.getName());
        fill(inv, glass(state));

        boolean leader = state.isLeader(player.getUniqueId());

        int slot = 10;
        slot = addHead(inv, slot, state.getLeader(), "§6★ Глава", state, leader);
        for (UUID u : state.getDeputies()) {
            if (slot > 43) break;
            slot = addHead(inv, slot, u, "§b⬆ Заместитель", state, leader);
        }
        for (UUID u : state.getMembers()) {
            if (slot > 43) break;
            slot = addHead(inv, slot, u, "§7● Житель", state, leader);
        }

        item(inv, 49, Material.ARROW, "§7← Назад", "§7Вернуться в меню");
        player.openInventory(inv);
    }

    // ===================================================================
    // СПИСОК ПРОВИНЦИЙ
    // ===================================================================
    public void openProvinceListMenu(Player player, State state) {
        openProvinceListMenu(player, state, 0);
    }

    public void openProvinceListMenu(Player player, State state, int page) {
        List<Province> list = new ArrayList<>(plugin.getProvinceManager().getProvincesOf(state.getId()));
        list.sort(Comparator.comparing(Province::getName, String.CASE_INSENSITIVE_ORDER));
        int totalPages = Math.max(1, (int) Math.ceil(list.size() / (double) PROVINCE_PAGE_SLOTS.length));
        page = Math.max(0, Math.min(page, totalPages - 1));
        Inventory inv = Bukkit.createInventory(null, 54,
            TAG_PROVINCE_LIST + state.getColor() + "🗺 Провинции " + state.getName()
                + " §8#" + page + "/" + totalPages);
        fill(inv, glass(state));

        boolean priv = state.isPrivileged(player.getUniqueId());
        int start = page * PROVINCE_PAGE_SLOTS.length;
        int end = Math.min(list.size(), start + PROVINCE_PAGE_SLOTS.length);
        for (int i = start; i < end; i++) {
            Province p = list.get(i);
            int slot = PROVINCE_PAGE_SLOTS[i - start];
            boolean cap = p.getId().equals(state.getCapitalProvinceId());
            String mayor = p.getMayorId() != null
                ? name(p.getMayorId()) : "§7Нет";
            Material provinceIcon = provinceIcon(p, cap);
            item(inv, slot, provinceIcon,
                (cap ? "§6★ " : "§a") + p.getName(),
                "§7Казна: §b" + p.getTreasury() + " §b💎",
                p.getType() == Province.Type.SEA ? "§9Морская провинция" : "§7Мэр: §f" + mayor,
                "§7Налог/нед: §c" + p.getWeeklyTax(plugin) + " §b💎",
                cap ? "§6★ Столица" : "",
                "", "§eНажмите для управления");
        }

        // Захватить нейтральную под ногами
        Province under = plugin.getProvinceManager().getProvinceAt(player.getLocation());
        if (under != null && under.getType() == Province.Type.NEUTRAL && priv) {
            item(inv, 47, Material.DIAMOND_SWORD, "§a+ Захватить провинцию",
                "§7Провинция под ногами: §f" + under.getName(),
                "§7Стоимость: §b" + plugin.getConfig().getInt("prices.claim-province", 30) + " §b💎",
                "", "§eНажмите для захвата");
        }

        if (page > 0) item(inv, 45, Material.ARROW, "§7← Предыдущая", "§7Страница " + page);
        item(inv, 49, Material.ARROW, "§7← Назад", "");
        if (page < totalPages - 1) item(inv, 53, Material.ARROW, "§aСледующая →", "§7Страница " + (page + 2));
        player.openInventory(inv);
    }

    // ===================================================================
    // ПРОСМОТР КОНКРЕТНОЙ ПРОВИНЦИИ
    // ===================================================================
    public void openProvinceMenu(Player player, Province province) {
        State state = province.getStateId() != null
            ? plugin.getStateManager().getState(province.getStateId()) : null;
        State playerState = plugin.getStateManager().getStateOf(player.getUniqueId());
        boolean priv = playerState != null && state != null
            && playerState.getId().equals(state.getId())
            && playerState.isPrivileged(player.getUniqueId());
        boolean leader = playerState != null && state != null
            && playerState.getId().equals(state.getId())
            && playerState.isLeader(player.getUniqueId());

        Inventory inv = Bukkit.createInventory(null, 45,
            TAG_PROVINCE_VIEW + "§6🗺 " + province.getName());
        fill(inv, state != null ? glass(state) : gray());

        // Инфо
        item(inv, 20, Material.NAME_TAG, "§e✦ " + province.getName(),
            "§7Тип: §f" + typeStr(province.getType()),
            state != null ? "§7Государство: " + state.getColor() + state.getName() : "§7Нейтральная",
            province.getType() == Province.Type.SEA
                ? "§9Морская провинция"
                : province.getMayorId() != null ? "§7Мэр: §f" + name(province.getMayorId()) : "§7Без мэра",
            "§7Казна: §b" + province.getTreasury() + " §b💎",
            "§7Налог/нед: §c" + province.getWeeklyTax(plugin) + " §b💎");

        // Переименовать (привилегированные)
        if (priv) {
            item(inv, 29, Material.WRITABLE_BOOK, "§b✏ Переименовать",
                "§7Текущее: §f" + province.getName(),
                "", "§eНажмите для переименования");
        }

        // Назначить мэра (только глава)
        if (leader && province.getType() != Province.Type.SEA) {
            item(inv, 31, Material.PLAYER_HEAD, "§d✦ Назначить мэра",
                province.getMayorId() != null
                    ? "§7Мэр: §f" + name(province.getMayorId()) : "§7Мэр не назначен",
                "", "§eНажмите для назначения");
        }

        // Захватить (нейтральная)
        if (province.getType() == Province.Type.NEUTRAL && playerState != null) {
            item(inv, 33, Material.DIAMOND_SWORD, "§a⚔ Захватить",
                "§7Стоимость: §b" + plugin.getConfig().getInt("prices.claim-province", 30) + " §b💎",
                "", "§eНажмите для захвата");
        }

        // Освободить (только глава, своя провинция)
        if (leader && province.isOwned()) {
            item(inv, 35, Material.BARRIER,
                province.getType() == Province.Type.SEA ? "§c✖ Расформировать" : "§c✖ Освободить",
                province.getType() == Province.Type.SEA
                    ? "§7Расформировать морскую провинцию"
                    : "§7Вернуть в нейтральный статус",
                "", "§cНажмите для освобождения");
        }

        item(inv, 40, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ===================================================================
    // КАЗНА
    // ===================================================================
    public void openTreasuryGui(Player player, State state, String action) {
        Inventory inv = Bukkit.createInventory(null, 45,
            TAG_TREASURY + "§6💎 Казна " + state.getName());
        fill(inv, glass(state));

        int weekly = weeklyTax(state.getId());
        long dias = state.getTreasuryDiamondOre();
        long scrap = state.getTreasuryNetheriteScrap();

        item(inv, 13, Material.GOLD_BLOCK, "§6✦ Баланс казны",
            "§b💎 Алмазная руда: §f" + dias,
            "§5🔩 Незер лом: §f" + scrap,
            "§7Налог/нед: §c" + weekly + " §b💎",
            "§7Запас: §e" + (weekly > 0 ? dias / weekly : "∞") + " §7нед");

        boolean priv = state.isPrivileged(player.getUniqueId());

        // Пополнить казну
        item(inv, 29, Material.DIAMOND_ORE, "§a+ Пополнить §b💎",
            "§7Переложить алмазную руду из инвентаря",
            "§7в казну государства",
            "", "§eНажмите и введите кол-во");

        item(inv, 31, Material.NETHERITE_SCRAP, "§a+ Пополнить §5🔩",
            "§7Переложить незер лом из инвентаря",
            "§7в казну государства",
            "", "§eНажмите и введите кол-во");

        // Снять (только глава и замы)
        if (priv) {
            item(inv, 33, Material.DIAMOND_ORE, "§c- Снять §b💎",
                "§7Снять алмазную руду из казны",
                "§7В наличии: §f" + dias,
                "", "§eНажмите и введите кол-во");

            item(inv, 35, Material.NETHERITE_SCRAP, "§c- Снять §5🔩",
                "§7Снять незер лом из казны",
                "§7В наличии: §f" + scrap,
                "", "§eНажмите и введите кол-во");
        }

        item(inv, 40, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ===================================================================
    // ПРАВА МЭРОВ
    // ===================================================================
    public void openMayorPermsMenu(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_MAYOR_PERMS + "§c⚙ Права мэров");
        fill(inv, gray());

        boolean leader = state.isLeader(player.getUniqueId());
        toggle(inv, 10, Material.WRITABLE_BOOK, "Изменять MOTD",    state.isMayorsCanSetMotd(),     leader);
        toggle(inv, 11, Material.PLAYER_HEAD,   "Пригл./исключать", state.isMayorsCanInviteKick(),  leader);
        toggle(inv, 12, Material.NAME_TAG,      "Переименовывать",  state.isMayorsCanRename(),      leader);
        toggle(inv, 13, Material.GOLD_NUGGET,   "Смотреть казну",   state.isMayorsCanViewTreasury(),leader);
        toggle(inv, 14, Material.PAPER,         "Ставить баннер",   state.isMayorsCanSetBanner(),   leader);
        toggle(inv, 15, Material.GRASS_BLOCK,   "Захватывать",      state.isMayorsCanClaim(),       leader);
        toggle(inv, 16, Material.BARRIER,       "Расформировывать", state.isMayorsCanDelete(),      leader);

        item(inv, 22, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ===================================================================
    // ТОП ГОСУДАРСТВ
    // ===================================================================
    public void openTopMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, TAG_TOP + "§6🏆 Топ государств");
        fill(inv, gray());

        item(inv, 11, Material.PLAYER_HEAD, "§b✦ По участникам",
            "§7Топ-10 по кол-ву жителей", "", "§eНажмите");
        item(inv, 13, Material.GRASS_BLOCK, "§a✦ По провинциям",
            "§7Топ-10 по кол-ву провинций", "", "§eНажмите");
        item(inv, 15, Material.GOLD_BLOCK, "§6✦ По казне",
            "§7Топ-10 по балансу казны", "", "§eНажмите");

        player.openInventory(inv);
    }

    public void openTopList(Player player, String type) {
        Inventory inv = Bukkit.createInventory(null, 54,
            TAG_TOP + "§6🏆 Топ: " + type);
        fill(inv, gray());

        List<State> all = new ArrayList<>(plugin.getStateManager().getAllStates());
        switch (type) {
            case "members"   -> all.sort((a, b) -> b.getAllMembers().size() - a.getAllMembers().size());
            case "provinces" -> all.sort((a, b) ->
                plugin.getProvinceManager().getProvinceCountOf(b.getId()) -
                plugin.getProvinceManager().getProvinceCountOf(a.getId()));
            case "balance"   -> all.sort((a, b) ->
                Long.compare(b.getTreasuryDiamondOre(), a.getTreasuryDiamondOre()));
        }

        int[] slots = {10,11,12,13,14,15,16,19,20,21};
        String[] medals = {"§6①","§7②","§7③","§7④","§7⑤","§7⑥","§7⑦","§7⑧","§7⑨","§7⑩"};
        for (int i = 0; i < Math.min(10, all.size()); i++) {
            State s = all.get(i);
            String val = switch (type) {
                case "members"   -> s.getAllMembers().size() + " §7жителей";
                case "provinces" -> plugin.getProvinceManager().getProvinceCountOf(s.getId()) + " §7провинций";
                case "balance"   -> "§b" + s.getTreasuryDiamondOre() + " §b💎";
                default -> "";
            };
            item(inv, slots[i], Material.PLAYER_HEAD,
                medals[i] + " " + s.getColor() + s.getName(),
                "§7" + val,
                "§7Участников: §f" + s.getAllMembers().size());
        }

        item(inv, 49, Material.ARROW, "§7← Назад в топ", "§7Вернуться к категориям");
        player.openInventory(inv);
    }
    // ===================================================================
    public void openColorPicker(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 54,
            TAG_COLOR_PICK + "§f🎨 Цвет: " + state.getName());
        fill(inv, gray());

        ChatColor[] colors = {
            ChatColor.RED, ChatColor.DARK_RED,
            ChatColor.GOLD, ChatColor.YELLOW,
            ChatColor.GREEN, ChatColor.DARK_GREEN,
            ChatColor.AQUA, ChatColor.DARK_AQUA,
            ChatColor.BLUE, ChatColor.DARK_BLUE,
            ChatColor.LIGHT_PURPLE, ChatColor.DARK_PURPLE,
            ChatColor.WHITE, ChatColor.GRAY,
            ChatColor.DARK_GRAY, ChatColor.BLACK
        };
        Material[] wools = {
            Material.RED_WOOL, Material.RED_WOOL,
            Material.ORANGE_WOOL, Material.YELLOW_WOOL,
            Material.LIME_WOOL, Material.GREEN_WOOL,
            Material.CYAN_WOOL, Material.CYAN_WOOL,
            Material.BLUE_WOOL, Material.BLUE_WOOL,
            Material.MAGENTA_WOOL, Material.PURPLE_WOOL,
            Material.WHITE_WOOL, Material.LIGHT_GRAY_WOOL,
            Material.GRAY_WOOL, Material.BLACK_WOOL
        };
        int[] colorSlots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29};
        for (int i = 0; i < colors.length; i++) {
            ChatColor c = colors[i];
            item(inv, colorSlots[i], wools[i],
                c + c.name(),
                "§7Нажмите для выбора");
        }

        item(inv, 49, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ===================================================================
    // БАННЕР
    // ===================================================================
    public void openBannerGui(Player player, State state) {
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_BANNER + "§f🚩 Баннер: " + state.getName());
        fill(inv, glass(state));

        ItemStack current = bannerPreview(state);
        ItemMeta currentMeta = current.getItemMeta();
        currentMeta.setDisplayName("§7Текущий баннер");
        currentMeta.setLore(Arrays.asList(
            "§7Поместите баннер в слот справа",
            "§7чтобы установить его как баннер государства"
        ));
        current.setItemMeta(currentMeta);
        inv.setItem(11, current);

        item(inv, 13, Material.LIME_DYE, "§aУстановить баннер",
            "§7Поместите баннер в центральный слот",
            "§7и нажмите эту кнопку");

        // Слот 15 — для баннера игрока (пустой, туда кладут)
        item(inv, 15, Material.PAPER, "§e← Поместите баннер сюда",
            "§7Возьмите баннер из инвентаря",
            "§7и положите в этот слот");

        item(inv, 22, Material.ARROW, "§7← Назад", "");
        player.openInventory(inv);
    }

    // ===================================================================
    // СОЗДАНИЕ ГОСУДАРСТВА
    // ===================================================================
    public void openStateCreationGui(Player player, Province province, int cost) {
        player.closeInventory();
        me.evropa.states.listeners.ChatListener.awaitingInput.put(
            player.getUniqueId(), new Object[]{"state_create", province, cost});
        player.sendMessage("§8§m                                        ");
        player.sendMessage("§6  ⚑ Создание государства");
        player.sendMessage("§7  Столичная провинция: §f" + province.getName());
        player.sendMessage("§7  Стоимость: §b" + cost + " §b💎");
        player.sendMessage("§7  Введите название государства в чат:");
        player.sendMessage("§8§m                                        ");
    }

    public void openTaxInfoGui(Player player, State state) {
        openTreasuryGui(player, state, "info");
    }

    public void openSeaTerritoryGui(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27,
            TAG_SEA_TERRITORY + "§9⚓ Морская территория");
        fill(inv, gray());

        item(inv, 11, Material.LIGHT_BLUE_WOOL, "§bМаленькая",
            "§7Радиус: §f25 блоков",
            "§7Цена: §b15 АР",
            "§7Налог: §b5 АР/нед.",
            "", "§eНажмите для создания");

        item(inv, 13, Material.BLUE_WOOL, "§9Средняя",
            "§7Радиус: §f40 блоков",
            "§7Цена: §b25 АР",
            "§7Налог: §b10 АР/нед.",
            "", "§eНажмите для создания");

        item(inv, 15, Material.CYAN_WOOL, "§3Большая",
            "§7Радиус: §f60 блоков",
            "§7Цена: §b40 АР",
            "§7Налог: §b15 АР/нед.",
            "", "§eНажмите для создания");

        item(inv, 22, Material.BARRIER, "§cОтмена", "§7Закрыть меню");
        player.openInventory(inv);
    }

    // ===================================================================
    // ВСПОМОГАТЕЛЬНЫЕ
    // ===================================================================

    public static void playSuccess(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.2f);
    }
    public static void playError(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.0f);
    }
    public static void playInvite(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.0f);
    }

    private int addHead(Inventory inv, int slot, UUID uuid, String role, State state, boolean leader) {
        boolean online = plugin.getServer().getPlayer(uuid) != null;
        List<String> lore = new ArrayList<>(Arrays.asList(
            role,
            "§7Статус: " + (online ? "§aОнлайн" : "§7Оффлайн"),
            ""
        ));
        if (leader && !uuid.equals(uuid)) lore.add("§eЛКМ — управление");

        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();
        meta.setDisplayName((online ? "§a" : "§7") + name(uuid));
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
        meta.setLore(lore);
        skull.setItemMeta(meta);
        inv.setItem(slot, skull);
        slot++;
        if (slot % 9 == 8) slot += 2;
        return slot;
    }

    private void skull(Inventory inv, int slot, UUID uuid, String name, String... lore) {
        ItemStack s = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta m = (SkullMeta) s.getItemMeta();
        m.setDisplayName(name);
        m.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
        m.setLore(Arrays.asList(lore));
        s.setItemMeta(m);
        inv.setItem(slot, s);
    }

    private void fill(Inventory inv, ItemStack glass) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, glass);
        }
    }

    private void toggle(Inventory inv, int slot, Material mat, String label,
                        boolean enabled, boolean canEdit) {
        item(inv, slot, mat,
            (enabled ? "§a✔ " : "§c✘ ") + label,
            "§7Статус: " + (enabled ? "§aВкл" : "§cВыкл"),
            canEdit ? "§eНажмите для переключения" : "§7Только глава");
    }

    public void item(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(name);
        m.setLore(Arrays.asList(lore));
        i.setItemMeta(m);
        inv.setItem(slot, i);
    }

    private ItemStack glass(State state) {
        // Всегда серый фон — не зависит от цвета государства
        return pane(Material.GRAY_STAINED_GLASS_PANE);
    }

    private ItemStack gray() { return pane(Material.GRAY_STAINED_GLASS_PANE); }

    private ItemStack pane(Material mat) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName(" ");
        i.setItemMeta(m);
        return i;
    }

    private int weeklyTax(String stateId) {
        return plugin.getProvinceManager().getProvincesOf(stateId).stream()
            .mapToInt(p -> p.getWeeklyTax(plugin)).sum();
    }

    private String name(UUID uuid) {
        var p = plugin.getServer().getOfflinePlayer(uuid);
        return p.getName() != null ? p.getName() : uuid.toString().substring(0, 8);
    }

    private String typeStr(Province.Type t) {
        return switch (t) {
            case NEUTRAL -> "§7Нейтральная";
            case STATE   -> "§aГосударство";
            case SEA     -> "§9Морская";
            case SPAWN   -> "§eСпавн";
        };
    }

    private Material provinceIcon(Province province, boolean capital) {
        if (capital) return Material.BEACON;
        return switch (province.getType()) {
            case SEA -> Material.BLUE_WOOL;
            case SPAWN -> Material.NETHER_STAR;
            default -> Material.GRASS_BLOCK;
        };
    }

    private ItemStack bannerPreview(State state) {
        ItemStack bannerPreview = state.getBannerItem();
        if (bannerPreview == null || !bannerPreview.getType().name().contains("BANNER")) {
            return new ItemStack(Material.WHITE_BANNER);
        }
        return bannerPreview.clone();
    }
}
