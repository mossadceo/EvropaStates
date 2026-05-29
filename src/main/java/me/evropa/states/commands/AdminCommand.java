package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.stream.Collectors;

/**
 * /statesadmin — полный административный функционал управления государствами и провинциями.
 *
 * Пермишины:
 *   evropastates.admin            — полный доступ ко всем командам (default: op)
 *   evropastates.admin.provinces  — управление провинциями
 *   evropastates.admin.states     — управление государствами
 *   evropastates.admin.members    — управление участниками/ролями
 *   evropastates.admin.economy    — управление казной/налогами/экономикой
 *   evropastates.admin.view       — просмотр информации (readonly)
 */
public class AdminCommand implements CommandExecutor, TabCompleter {

    private final EvropaStates plugin;

    // Pending confirmations: sender name -> action key
    private final Map<String, String> pendingConfirm = new HashMap<>();

    public AdminCommand(EvropaStates plugin) {
        this.plugin = plugin;
    }

    // =========================================================================
    // MAIN DISPATCHER
    // =========================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!hasAnyAdminPerm(sender)) {
            sender.sendMessage("§cНет доступа.");
            return true;
        }

        if (args.length == 0) {
            openAdminMenu(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {

            // ── ПРОВИНЦИИ ──────────────────────────────────────────────────────
            case "register"        -> cmdRegister(sender, args);
            case "rename"          -> cmdRename(sender, args);
            case "removefrstate"   -> cmdRemoveFromState(sender, args);
            case "setmayor"        -> cmdSetMayor(sender, args);
            case "removemayor"     -> cmdRemoveMayor(sender, args);
            case "setcapital"      -> cmdSetCapital(sender, args);
            case "claim"           -> cmdClaim(sender, args);
            case "release"         -> cmdRelease(sender, args);
            case "settype"         -> cmdSetType(sender, args);
            case "listprovinces"   -> cmdListProvinces(sender, args);
            case "provinceinfo"    -> cmdProvinceInfo(sender, args);
            case "treasury"        -> cmdTreasury(sender, args);

            // ── ГОСУДАРСТВА ────────────────────────────────────────────────────
            case "createstate"     -> cmdCreateState(sender, args);
            case "deletestate"     -> cmdDeleteState(sender, args);
            case "renamestate"     -> cmdRenameState(sender, args);
            case "setleader"       -> cmdSetLeader(sender, args);
            case "setdeputy"       -> cmdSetDeputy(sender, args);
            case "removemember"    -> cmdRemoveMember(sender, args);
            case "addmember"       -> cmdAddMember(sender, args);
            case "setmotd"         -> cmdSetMotd(sender, args);
            case "setcolor"        -> cmdSetColor(sender, args);
            case "listmembers"     -> cmdListMembers(sender, args);
            case "stateinfo"       -> cmdStateInfo(sender, args);
            case "liststates"      -> cmdListStates(sender, args);
            case "statestats"      -> cmdStateStats(sender, args);

            // ── ЭКОНОМИКА ──────────────────────────────────────────────────────
            case "give"            -> cmdGive(sender, args);
            case "take"            -> cmdTake(sender, args);
            case "settax"          -> cmdSetTax(sender, args);
            case "collecttax"      -> cmdCollectTax(sender, args);
            case "setrate"         -> cmdSetRate(sender, args);
            case "freerent"        -> cmdFreeRent(sender, args);

            // ── SPAWN / MISC ────────────────────────────────────────────────────
            case "setspawnleader"  -> cmdSetSpawnLeader(sender, args);

            // ── СИНХРОНИЗАЦИЯ ──────────────────────────────────────────────────
            case "sync"            -> cmdSync(sender, args);
            case "evmcdetail"      -> cmdEvmcDetail(sender, args);
            case "evmcsync"        -> cmdEvmcSync(sender, args);

            // ── ПОДТВЕРЖДЕНИЕ ──────────────────────────────────────────────────
            case "confirm"         -> cmdConfirm(sender);
            case "cancel"          -> cmdCancel(sender);

            // ── ПОМОЩЬ ─────────────────────────────────────────────────────────
            default                -> sendHelp(sender, args);
        }
        return true;
    }

    // =========================================================================
    // ПРОВИНЦИИ
    // =========================================================================

    /** /statesadmin register [region] [название] — зарегистрировать WG-регион как провинцию */
    private void cmdRegister(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }

        String regionName;
        String provinceName;
        String regionAtFeet = plugin.getWorldGuard().getRegionAt(player.getLocation());

        if (args.length >= 2) {
            if (regionAtFeet != null) {
                regionName = regionAtFeet;
                provinceName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            } else {
                regionName = args[1];
                provinceName = args.length >= 3
                    ? String.join(" ", Arrays.copyOfRange(args, 2, args.length))
                    : args[1];
            }
        } else {
            if (regionAtFeet == null) {
                sender.sendMessage("§cВы не стоите ни в одном WG-регионе.");
                sender.sendMessage("§7Использование: §e/statesadmin register [region] [название]");
                return;
            }
            regionName = regionAtFeet;
            provinceName = regionAtFeet;
        }

        Province existing = plugin.getProvinceManager().getProvinceByRegion(regionName);
        if (existing != null) {
            sender.sendMessage("§eРегион §f" + regionName + " §eуже зарегистрирован как провинция §f" + existing.getName() + "§e.");
            return;
        }

        Province p = plugin.getProvinceManager().registerProvince(
            regionName, provinceName, player.getWorld().getName(),
            Province.Type.NEUTRAL,
            player.getLocation().getX(), player.getLocation().getZ());
        sender.sendMessage("§aПровинция §e" + p.getName() + " §aзарегистрирована (регион §e" + regionName + "§a).");
        log(sender, "REGISTER_PROVINCE", p.getId(), regionName);
    }

    /** /statesadmin rename <провинция> <новое название> — переименовать провинцию */
    private void cmdRename(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin rename <провинция> <новое название>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена: §e" + args[1]); return; }
        String newName = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        Province dup = plugin.getProvinceManager().getProvinceByName(newName);
        if (dup != null && !dup.getId().equals(province.getId())) {
            sender.sendMessage("§cПровинция с названием §e" + newName + " §cуже существует.");
            return;
        }
        String oldName = province.getName();
        province.setName(newName);
        plugin.getProvinceManager().saveProvince(province);
        State st = province.getStateId() != null ? plugin.getStateManager().getState(province.getStateId()) : null;
        plugin.getBlueMap().updateProvince(province, st);
        sender.sendMessage("§aПровинция §e" + oldName + " §aпереименована в §e" + newName + "§a.");
        log(sender, "RENAME_PROVINCE", province.getId(), oldName + " -> " + newName);
    }

    /** /statesadmin removefrstate <провинция> — убрать провинцию из государства (стаёт нейтральной, НЕ удаляется) */
    private void cmdRemoveFromState(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin removefrstate <провинция>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (province.getStateId() == null) { sender.sendMessage("§eПровинция и так нейтральная."); return; }

        State st = plugin.getStateManager().getState(province.getStateId());
        String stateName = st != null ? st.getName() : "?";
        // Если это столица — снимаем столицу
        if (st != null && province.getId().equals(st.getCapitalProvinceId())) {
            st.setCapitalProvinceId(null);
            plugin.getStateManager().saveState(st);
        }
        boolean sea = province.getType() == Province.Type.SEA;
        plugin.getProvinceManager().releaseProvince(province);
        sender.sendMessage(sea
            ? "§aМорская провинция §e" + province.getName() + " §aудалена из государства §e" + stateName + "§a."
            : "§aПровинция §e" + province.getName() + " §aосвобождена из государства §e" + stateName + "§a (стала нейтральной).");
        log(sender, "REMOVE_PROVINCE_FROM_STATE", province.getId(), stateName);
    }

    /** /statesadmin setmayor <провинция> <игрок> — назначить мэра провинции */
    private void cmdSetMayor(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin setmayor <провинция> <игрок>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (province.getStateId() == null) { sender.sendMessage("§cПровинция нейтральная — у неё не может быть мэра."); return; }
        if (province.getType() == Province.Type.SEA) { sender.sendMessage("§cМорская провинция не может иметь мэра."); return; }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[2]);
        if (!target.hasPlayedBefore() && Bukkit.getPlayer(args[2]) == null) {
            sender.sendMessage("§cИгрок §e" + args[2] + " §cне найден."); return;
        }

        plugin.getProvinceManager().setMayor(province, target.getUniqueId());
        sender.sendMessage("§aМэром провинции §e" + province.getName() + " §aназначен §e" + target.getName() + "§a.");
        log(sender, "SET_MAYOR", province.getId(), target.getUniqueId().toString());
    }

    /** /statesadmin removemayor <провинция> — снять мэра провинции */
    private void cmdRemoveMayor(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin removemayor <провинция>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (province.getType() == Province.Type.SEA) { sender.sendMessage("§cМорская провинция не может иметь мэра."); return; }
        if (!province.hasMayor()) { sender.sendMessage("§eУ провинции нет мэра."); return; }

        String mayorName = getMayorName(province);
        province.setMayorId(null);
        plugin.getProvinceManager().saveProvince(province);
        sender.sendMessage("§aМэр §e" + mayorName + " §aснят с провинции §e" + province.getName() + "§a.");
        log(sender, "REMOVE_MAYOR", province.getId(), mayorName);
    }

    /** /statesadmin setcapital <государство> <провинция> — принудительно сменить столицу */
    private void cmdSetCapital(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin setcapital <государство> <провинция>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        Province province = findProvince(args[2]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (!state.getId().equals(province.getStateId())) {
            sender.sendMessage("§cПровинция §e" + province.getName() + " §cне принадлежит государству §e" + state.getName() + "§c.");
            return;
        }
        state.setCapitalProvinceId(province.getId());
        state.setLastCapitalTransfer(System.currentTimeMillis());
        province.setMayorId(state.getLeader());
        plugin.getProvinceManager().saveProvince(province);
        plugin.getStateManager().saveState(state);
        plugin.getBlueMap().updateProvince(province, state);
        sender.sendMessage("§aСтолица государства §e" + state.getName() + " §aсменена на провинцию §e" + province.getName() + "§a.");
        log(sender, "SET_CAPITAL", state.getId(), province.getId());
    }

    /** /statesadmin claim <провинция> <государство> [мэр] — принудительно передать провинцию государству */
    private void cmdClaim(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin claim <провинция> <государство> [мэр]"); return; }

        Province province = findProvince(args[1]);
        State state = findState(args[2]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }

        // Если провинция уже в другом государстве — сначала освобождаем
        if (province.getStateId() != null && !province.getStateId().equals(state.getId())) {
            plugin.getProvinceManager().releaseProvince(province);
        }

        UUID mayorId = null;
        if (args.length >= 4) {
            OfflinePlayer mp = Bukkit.getOfflinePlayerIfCached(args[3]);
            if (mp == null) mp = Bukkit.getOfflinePlayer(args[3]);
            if (mp.hasPlayedBefore() || Bukkit.getPlayer(args[3]) != null) mayorId = mp.getUniqueId();
        }

        // Если провинция уже принадлежит этому государству — просто ставим мэра
        if (province.getStateId() != null && province.getStateId().equals(state.getId())) {
            if (province.getType() == Province.Type.SEA) {
                sender.sendMessage("§cМорская провинция не может иметь мэра.");
                return;
            }
            if (mayorId != null) {
                plugin.getProvinceManager().setMayor(province, mayorId);
                sender.sendMessage("§aМэр провинции §e" + province.getName() + " §aобновлён.");
            } else {
                sender.sendMessage("§eПровинция уже принадлежит государству §e" + state.getName() + "§e.");
            }
            return;
        }

        plugin.getProvinceManager().claimProvince(province, state, mayorId);
        sender.sendMessage("§aПровинция §e" + province.getName() + " §aпередана государству §e" + state.getName() + "§a.");
        log(sender, "FORCE_CLAIM", province.getId(), state.getId());
    }

    /** /statesadmin release <провинция> — освободить провинцию (нейтральная, без удаления) */
    private void cmdRelease(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin release <провинция>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (province.getStateId() == null) { sender.sendMessage("§eПровинция уже нейтральная."); return; }

        String stateName = getStateName(province.getStateId());
        boolean sea = province.getType() == Province.Type.SEA;
        plugin.getProvinceManager().releaseProvince(province);
        sender.sendMessage(sea
            ? "§aМорская провинция §e" + province.getName() + " §aудалена (была в §e" + stateName + "§a)."
            : "§aПровинция §e" + province.getName() + " §aосвобождена (была в §e" + stateName + "§a).");
        log(sender, "FORCE_RELEASE", province.getId(), stateName);
    }

    /** /statesadmin settype <провинция> <NEUTRAL|STATE|SEA|SPAWN> — сменить тип провинции */
    private void cmdSetType(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin settype <провинция> <NEUTRAL|STATE|SEA|SPAWN>"); return; }

        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        Province.Type type;
        try { type = Province.Type.valueOf(args[2].toUpperCase()); }
        catch (IllegalArgumentException e) { sender.sendMessage("§cНеверный тип. Допустимые: NEUTRAL, STATE, SEA, SPAWN"); return; }

        province.setType(type);
        plugin.getProvinceManager().saveProvince(province);
        State st = province.getStateId() != null ? plugin.getStateManager().getState(province.getStateId()) : null;
        plugin.getBlueMap().updateProvince(province, st);
        sender.sendMessage("§aТип провинции §e" + province.getName() + " §aизменён на §e" + type + "§a.");
        log(sender, "SET_PROVINCE_TYPE", province.getId(), type.name());
    }

    /** /statesadmin listprovinces [страница] [государство|neutral] — список провинций */
    private void cmdListProvinces(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        int page = 1;
        String filter = null;
        for (int i = 1; i < args.length; i++) {
            try { page = Integer.parseInt(args[i]); }
            catch (NumberFormatException e) { filter = args[i]; }
        }

        List<Province> all = new ArrayList<>(plugin.getProvinceManager().getAllProvinces());
        if (filter != null) {
            final String f = filter.toLowerCase();
            if (f.equals("neutral")) {
                all = all.stream().filter(p -> p.getStateId() == null).collect(Collectors.toList());
            } else {
                State fs = findState(filter);
                if (fs != null) {
                    final String sid = fs.getId();
                    all = all.stream().filter(p -> sid.equals(p.getStateId())).collect(Collectors.toList());
                }
            }
        }
        all.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));

        int perPage = 12, total = Math.max(1, (int) Math.ceil(all.size() / (double) perPage));
        page = Math.max(1, Math.min(page, total));
        int from = (page - 1) * perPage, to = Math.min(from + perPage, all.size());

        sender.sendMessage("§6═══ Провинции [" + page + "/" + total + "] (" + all.size() + " шт.) ═══");
        for (int i = from; i < to; i++) {
            Province p = all.get(i);
            String owner = p.getStateId() != null
                ? "§a" + getStateName(p.getStateId())
                : "§7нейтральная";
            String mayor = p.hasMayor() ? " §7мэр: §e" + getMayorName(p) : "";
            sender.sendMessage("§7" + (i + 1) + ". §e" + p.getName() + " §7[" + p.getRegionName() + "] → " + owner + mayor);
        }
        if (page < total) sender.sendMessage("§7Следующая: §e/statesadmin listprovinces " + (page + 1) + (filter != null ? " " + filter : ""));
    }

    /** /statesadmin provinceinfo <провинция> — подробная инфо о провинции */
    private void cmdProvinceInfo(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin provinceinfo <провинция>"); return; }
        Province p = findProvince(args[1]);
        if (p == null) { sender.sendMessage("§cПровинция не найдена."); return; }

        State st = p.getStateId() != null ? plugin.getStateManager().getState(p.getStateId()) : null;
        sender.sendMessage("§6══ Провинция: §e" + p.getName() + " §6══");
        sender.sendMessage("§7ID: §f" + p.getId());
        sender.sendMessage("§7WG-регион: §f" + p.getRegionName());
        sender.sendMessage("§7Тип: §f" + p.getType());
        sender.sendMessage("§7Мир: §f" + p.getWorldName());
        sender.sendMessage("§7Координаты: §f" + (int) p.getCenterX() + ", " + (int) p.getCenterZ());
        sender.sendMessage("§7Государство: §f" + (st != null ? st.getName() : "нейтральная"));
        sender.sendMessage("§7Мэр: §f" + (p.hasMayor() ? getMayorName(p) : "нет"));
        sender.sendMessage("§7Казна: §b" + p.getTreasury() + " 💎");
        sender.sendMessage("§7Налог/нед: §b" + p.getWeeklyTax(plugin) + " 💎");
        if (st != null && p.getId().equals(st.getCapitalProvinceId())) sender.sendMessage("§6★ Столица государства");
    }

    /** /statesadmin treasury province <провинция> <give|take> <сумма> — управление казной провинции */
    private void cmdTreasury(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        // /statesadmin treasury province <провинция> <give|take> <сумма>
        if (args.length < 5 || !args[1].equalsIgnoreCase("province")) {
            sender.sendMessage("§cИспользование: /statesadmin treasury province <провинция> <give|take> <сумма>");
            return;
        }
        Province p = findProvince(args[2]);
        if (p == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        long amount;
        try { amount = Long.parseLong(args[4]); } catch (NumberFormatException e) { sender.sendMessage("§cНеверное число."); return; }
        if (amount <= 0) { sender.sendMessage("§cСумма должна быть больше 0."); return; }

        if (args[3].equalsIgnoreCase("give")) {
            p.addToTreasury(amount);
            plugin.getProvinceManager().saveProvince(p);
            sender.sendMessage("§aКазна провинции §e" + p.getName() + "§a пополнена на §b" + amount + " 💎§a. Итого: §b" + p.getTreasury());
            log(sender, "TREASURY_PROVINCE_GIVE", p.getId(), String.valueOf(amount));
        } else if (args[3].equalsIgnoreCase("take")) {
            if (!p.takeTreasury(amount)) {
                sender.sendMessage("§cВ казне провинции только §b" + p.getTreasury() + " 💎§c.");
                return;
            }
            plugin.getProvinceManager().saveProvince(p);
            sender.sendMessage("§aИз казны провинции §e" + p.getName() + "§a снято §b" + amount + " 💎§a. Остаток: §b" + p.getTreasury());
            log(sender, "TREASURY_PROVINCE_TAKE", p.getId(), String.valueOf(amount));
        } else {
            sender.sendMessage("§cДействие: give или take.");
        }
    }

    // =========================================================================
    // ГОСУДАРСТВА
    // =========================================================================

    /** /statesadmin createstate <название> <цвет> <игрок|none> — создать государство без главы или с ним */
    private void cmdCreateState(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 3) {
            sender.sendMessage("§cИспользование: /statesadmin createstate <название> <цвет> [игрок|none]");
            sender.sendMessage("§7Цвета: RED, BLUE, GREEN, GOLD, AQUA, LIGHT_PURPLE, YELLOW, WHITE, GRAY, DARK_RED, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_PURPLE, DARK_GRAY");
            return;
        }
        String name = args[1];
        if (plugin.getStateManager().isStateNameTaken(name, null)) {
            sender.sendMessage("§cГосударство с названием §e" + name + " §cуже существует.");
            return;
        }

        ChatColor color;
        try { color = ChatColor.valueOf(args[2].toUpperCase()); }
        catch (IllegalArgumentException e) { sender.sendMessage("§cНеверный цвет: §e" + args[2]); return; }
        String colorHex = chatColorToHex(color);

        UUID leaderUUID;
        String leaderName;
        if (args.length >= 4 && !args[3].equalsIgnoreCase("none")) {
            OfflinePlayer lp = Bukkit.getOfflinePlayerIfCached(args[3]);
            if (lp == null) lp = Bukkit.getOfflinePlayer(args[3]);
            if (!lp.hasPlayedBefore() && Bukkit.getPlayer(args[3]) == null) {
                sender.sendMessage("§cИгрок §e" + args[3] + " §cне найден. Для создания без главы используйте 'none'.");
                return;
            }
            if (plugin.getStateManager().isInState(lp.getUniqueId())) {
                sender.sendMessage("§cИгрок §e" + lp.getName() + " §cуже в государстве.");
                return;
            }
            leaderUUID = lp.getUniqueId();
            leaderName = lp.getName();
        } else {
            // Создаём государство без реального главы — используем специальный UUID
            leaderUUID = new UUID(0L, 0L);
            leaderName = "none";
        }

        State state = plugin.getStateManager().createState(name, color, colorHex, leaderUUID, null);
        if (state == null) { sender.sendMessage("§cОшибка при создании государства."); return; }

        if (leaderName.equals("none")) {
            sender.sendMessage("§aГосударство §e" + name + " §aсоздано §7(без главы)§a. ID: §e" + state.getId());
            sender.sendMessage("§7Назначьте главу: §e/statesadmin setleader " + name + " <игрок>");
        } else {
            sender.sendMessage("§aГосударство §e" + name + " §aсоздано. Глава: §e" + leaderName + "§a.");
        }
        log(sender, "ADMIN_CREATE_STATE", state.getId(), name + " leader=" + leaderName);
    }

    /** /statesadmin deletestate <государство> — удалить государство (с подтверждением) */
    private void cmdDeleteState(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin deletestate <государство>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }

        int provinces = plugin.getProvinceManager().getProvinceCountOf(state.getId());
        int members = state.getAllMembers().size();

        String key = "deletestate:" + state.getId();
        if (pendingConfirm.getOrDefault(sender.getName(), "").equals(key)) {
            // Подтверждено
            pendingConfirm.remove(sender.getName());
            plugin.getStateManager().deleteState(state);
            sender.sendMessage("§aГосударство §e" + state.getName() + " §aудалено. Провинций освобождено: §e" + provinces + "§a.");
            log(sender, "ADMIN_DELETE_STATE", state.getId(), state.getName());
        } else {
            pendingConfirm.put(sender.getName(), key);
            sender.sendMessage("§c⚠ ВНИМАНИЕ! Вы удалите государство §e" + state.getName() + "§c.");
            sender.sendMessage("§7Участников: §e" + members + " §7| Провинций: §e" + provinces);
            sender.sendMessage("§7Все провинции станут нейтральными. Казна будет обнулена.");
            sender.sendMessage("§aВведите §e/statesadmin confirm §aдля подтверждения или §e/statesadmin cancel §aдля отмены.");
        }
    }

    /** /statesadmin renamestate <государство> <новое название> — переименовать государство */
    private void cmdRenameState(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin renamestate <государство> <новое название>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        String newName = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        if (plugin.getStateManager().isStateNameTaken(newName, state.getId())) {
            sender.sendMessage("§cГосударство с названием §e" + newName + " §cуже существует."); return;
        }
        String oldName = state.getName();
        state.setName(newName);
        plugin.getStateManager().saveState(state);
        plugin.getBlueMap().updateAllProvinces(state);
        sender.sendMessage("§aГосударство §e" + oldName + " §aпереименовано в §e" + newName + "§a.");
        log(sender, "ADMIN_RENAME_STATE", state.getId(), oldName + " -> " + newName);
    }

    /** /statesadmin setleader <государство> <игрок> — назначить нового главу */
    private void cmdSetLeader(CommandSender sender, String[] args) {
        if (!perm(sender, "members")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin setleader <государство> <игрок>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[2]);
        if (!target.hasPlayedBefore() && Bukkit.getPlayer(args[2]) == null) {
            sender.sendMessage("§cИгрок §e" + args[2] + " §cне найден."); return;
        }

        UUID newLeaderUUID = target.getUniqueId();
        String newLeaderName = target.getName();
        String oldLeaderName = getPlayerName(state.getLeader());

        // Если игрок не в государстве — сначала добавить
        if (!state.isMember(newLeaderUUID)) {
            plugin.getStateManager().addMember(state, newLeaderUUID);
        }
        plugin.getStateManager().transferLeadership(state, newLeaderUUID);
        sender.sendMessage("§aГлава государства §e" + state.getName() + " §aсменён: §e" + oldLeaderName + " §7→ §e" + newLeaderName + "§a.");
        log(sender, "ADMIN_SET_LEADER", state.getId(), newLeaderUUID.toString());
    }

    /** /statesadmin setdeputy <государство> <игрок> — назначить/снять заместителя */
    private void cmdSetDeputy(CommandSender sender, String[] args) {
        if (!perm(sender, "members")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin setdeputy <государство> <игрок>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[2]);
        UUID uuid = target.getUniqueId();

        if (state.isDeputy(uuid)) {
            plugin.getStateManager().demoteDeputy(state, uuid);
            sender.sendMessage("§aИгрок §e" + target.getName() + " §aразжалован до члена в государстве §e" + state.getName() + "§a.");
        } else {
            if (!state.isMember(uuid)) plugin.getStateManager().addMember(state, uuid);
            plugin.getStateManager().promoteToDeputy(state, uuid);
            sender.sendMessage("§aИгрок §e" + target.getName() + " §aназначен заместителем в государстве §e" + state.getName() + "§a.");
        }
        log(sender, "ADMIN_SET_DEPUTY", state.getId(), uuid.toString());
    }

    /** /statesadmin addmember <государство> <игрок> — добавить игрока в государство */
    private void cmdAddMember(CommandSender sender, String[] args) {
        if (!perm(sender, "members")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin addmember <государство> <игрок>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[2]);
        if (!target.hasPlayedBefore() && Bukkit.getPlayer(args[2]) == null) {
            sender.sendMessage("§cИгрок не найден."); return;
        }
        if (plugin.getStateManager().isInState(target.getUniqueId())) {
            sender.sendMessage("§cИгрок §e" + target.getName() + " §cуже в государстве §e"
                + getStateName(plugin.getStateManager().getStateOf(target.getUniqueId()).getId()) + "§c."); return;
        }
        plugin.getStateManager().addMember(state, target.getUniqueId());
        sender.sendMessage("§aИгрок §e" + target.getName() + " §aдобавлен в государство §e" + state.getName() + "§a.");
        log(sender, "ADMIN_ADD_MEMBER", state.getId(), target.getUniqueId().toString());
    }

    /** /statesadmin removemember <игрок> — исключить игрока из государства */
    private void cmdRemoveMember(CommandSender sender, String[] args) {
        if (!perm(sender, "members")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin removemember <игрок>"); return; }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[1]);
        State state = plugin.getStateManager().getStateOf(target.getUniqueId());
        if (state == null) { sender.sendMessage("§eИгрок §e" + target.getName() + " §eне состоит ни в одном государстве."); return; }
        if (state.isLeader(target.getUniqueId())) {
            sender.sendMessage("§cНельзя исключить главу государства. Сначала смените главу: /statesadmin setleader"); return;
        }
        plugin.getStateManager().removeMember(state, target.getUniqueId());
        sender.sendMessage("§aИгрок §e" + target.getName() + " §aисключён из государства §e" + state.getName() + "§a.");
        log(sender, "ADMIN_REMOVE_MEMBER", state.getId(), target.getUniqueId().toString());
    }

    /** /statesadmin setmotd <государство> <текст> — установить MOTD государства */
    private void cmdSetMotd(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin setmotd <государство> <текст>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        String motd = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        motd = ChatColor.translateAlternateColorCodes('&', motd);
        state.setMotd(motd);
        plugin.getStateManager().saveState(state);
        sender.sendMessage("§aMOTD государства §e" + state.getName() + " §aобновлено.");
        log(sender, "ADMIN_SET_MOTD", state.getId(), motd);
    }

    /** /statesadmin setcolor <государство> <цвет> — изменить цвет государства */
    private void cmdSetColor(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 3) {
            sender.sendMessage("§cИспользование: /statesadmin setcolor <государство> <цвет>");
            sender.sendMessage("§7Цвета: RED, BLUE, GREEN, GOLD, AQUA, LIGHT_PURPLE, YELLOW, WHITE, GRAY, DARK_RED, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_PURPLE, DARK_GRAY");
            return;
        }
        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        ChatColor color;
        try { color = ChatColor.valueOf(args[2].toUpperCase()); }
        catch (IllegalArgumentException e) { sender.sendMessage("§cНеверный цвет."); return; }

        state.setColor(color);
        state.setColorHex(chatColorToHex(color));
        plugin.getStateManager().saveState(state);
        plugin.getBlueMap().updateAllProvinces(state);
        sender.sendMessage("§aЦвет государства §e" + state.getName() + " §aизменён на " + color + "■§a.");
        log(sender, "ADMIN_SET_COLOR", state.getId(), color.name());
    }

    /** /statesadmin listmembers <государство> [страница] — список участников */
    private void cmdListMembers(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin listmembers <государство> [страница]"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        int page = args.length >= 3 ? parseInt(args[2], 1) : 1;

        List<String> lines = new ArrayList<>();
        lines.add("§6♛ §e" + getPlayerName(state.getLeader()) + " §6(Глава)");
        state.getDeputies().forEach(u -> lines.add("§a✦ §e" + getPlayerName(u) + " §a(Заместитель)"));
        state.getMembers().forEach(u -> lines.add("§7● §f" + getPlayerName(u)));

        int perPage = 15, total = Math.max(1, (int) Math.ceil(lines.size() / (double) perPage));
        page = Math.max(1, Math.min(page, total));
        int from = (page - 1) * perPage, to = Math.min(from + perPage, lines.size());

        sender.sendMessage("§6══ §e" + state.getName() + " §7— участники [" + page + "/" + total + "] §6══");
        for (int i = from; i < to; i++) sender.sendMessage(lines.get(i));
        if (page < total) sender.sendMessage("§7Следующая: §e/statesadmin listmembers " + args[1] + " " + (page + 1));
    }

    /** /statesadmin stateinfo <государство> — подробная инфо о государстве */
    private void cmdStateInfo(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin stateinfo <государство>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }

        int provinces = plugin.getProvinceManager().getProvinceCountOf(state.getId());
        sender.sendMessage("§6══ Государство: " + state.getColor() + state.getName() + " §6══");
        sender.sendMessage("§7ID: §f" + state.getId());
        sender.sendMessage("§7Цвет: " + state.getColor() + state.getColor().name());
        sender.sendMessage("§7Глава: §f" + getPlayerName(state.getLeader()));
        sender.sendMessage("§7Заместителей: §f" + state.getDeputies().size());
        sender.sendMessage("§7Участников: §f" + state.getAllMembers().size());
        sender.sendMessage("§7Провинций: §f" + provinces);
        sender.sendMessage("§7Казна: " + state.formatTreasury());
        Province cap = state.getCapitalProvinceId() != null ? plugin.getProvinceManager().getProvince(state.getCapitalProvinceId()) : null;
        sender.sendMessage("§7Столица: §f" + (cap != null ? cap.getName() : "не установлена"));
        sender.sendMessage("§7MOTD: §f" + (state.getMotd().isEmpty() ? "нет" : state.getMotd()));
        sender.sendMessage("§7Создано: §f" + new java.util.Date(state.getCreatedAt()));
    }

    /** /statesadmin liststates [страница] — список всех государств */
    private void cmdListStates(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        int page = args.length >= 2 ? parseInt(args[1], 1) : 1;

        List<State> all = new ArrayList<>(plugin.getStateManager().getAllStates());
        all.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        int perPage = 10, total = Math.max(1, (int) Math.ceil(all.size() / (double) perPage));
        page = Math.max(1, Math.min(page, total));
        int from = (page - 1) * perPage, to = Math.min(from + perPage, all.size());

        sender.sendMessage("§6══ Государства [" + page + "/" + total + "] (" + all.size() + " шт.) ══");
        for (int i = from; i < to; i++) {
            State s = all.get(i);
            int pc = plugin.getProvinceManager().getProvinceCountOf(s.getId());
            sender.sendMessage(s.getColor() + "■ §e" + s.getName() + " §7| пров: §f" + pc
                + " §7| чел: §f" + s.getAllMembers().size()
                + " §7| казна: §b" + s.getTreasuryDiamondOre() + "💎");
        }
        if (page < total) sender.sendMessage("§7Следующая: §e/statesadmin liststates " + (page + 1));
    }

    /** /statesadmin statestats — общая статистика сервера */
    private void cmdStateStats(CommandSender sender, String[] args) {
        if (!perm(sender, "view")) return;
        int states = plugin.getStateManager().getAllStates().size();
        int provinces = plugin.getProvinceManager().getAllProvinces().size();
        long neutral = plugin.getProvinceManager().getAllProvinces().stream().filter(p -> p.getStateId() == null).count();
        long owned = provinces - neutral;
        long totalTreasury = plugin.getStateManager().getAllStates().stream()
            .mapToLong(State::getTreasuryDiamondOre).sum();
        int totalMembers = plugin.getStateManager().getAllStates().stream()
            .mapToInt(s -> s.getAllMembers().size()).sum();

        sender.sendMessage("§6══ Статистика EvropaStates ══");
        sender.sendMessage("§7Государств: §e" + states);
        sender.sendMessage("§7Провинций всего: §e" + provinces + " §7(owned: §e" + owned + "§7, neutral: §e" + neutral + "§7)");
        sender.sendMessage("§7Игроков в государствах: §e" + totalMembers);
        sender.sendMessage("§7Суммарная казна: §b" + totalTreasury + " 💎");
    }

    // =========================================================================
    // ЭКОНОМИКА
    // =========================================================================

    /** /statesadmin give <государство> <diamond|netherite> <сумма> — пополнить казну */
    private void cmdGive(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        if (args.length < 4) { sender.sendMessage("§cИспользование: /statesadmin give <государство> <diamond|netherite> <сумма>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        long amount;
        try { amount = Long.parseLong(args[3]); } catch (NumberFormatException e) { sender.sendMessage("§cНеверное число."); return; }
        if (amount <= 0) { sender.sendMessage("§cСумма должна быть больше 0."); return; }

        if (args[2].equalsIgnoreCase("diamond")) {
            state.addDiamondOre(amount);
            plugin.getStateManager().saveState(state);
            sender.sendMessage("§aКазна §e" + state.getName() + "§a пополнена на §b" + amount + " 💎§a. Итого: §b" + state.getTreasuryDiamondOre());
        } else if (args[2].equalsIgnoreCase("netherite")) {
            state.addNetheriteScrap(amount);
            plugin.getStateManager().saveState(state);
            sender.sendMessage("§aКазна §e" + state.getName() + "§a пополнена на §5" + amount + " 🔩§a. Итого: §5" + state.getTreasuryNetheriteScrap());
        } else { sender.sendMessage("§cТип: diamond или netherite."); return; }
        log(sender, "ADMIN_GIVE_TREASURY", state.getId(), args[2] + "+" + amount);
    }

    /** /statesadmin take <государство> <diamond|netherite> <сумма> — снять из казны */
    private void cmdTake(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        if (args.length < 4) { sender.sendMessage("§cИспользование: /statesadmin take <государство> <diamond|netherite> <сумма>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        long amount;
        try { amount = Long.parseLong(args[3]); } catch (NumberFormatException e) { sender.sendMessage("§cНеверное число."); return; }
        if (amount <= 0) { sender.sendMessage("§cСумма должна быть больше 0."); return; }

        if (args[2].equalsIgnoreCase("diamond")) {
            if (!state.takeDiamondOre(amount)) { sender.sendMessage("§cВ казне только §b" + state.getTreasuryDiamondOre() + " 💎§c."); return; }
            plugin.getStateManager().saveState(state);
            sender.sendMessage("§aИз казны §e" + state.getName() + "§a снято §b" + amount + " 💎§a. Остаток: §b" + state.getTreasuryDiamondOre());
        } else if (args[2].equalsIgnoreCase("netherite")) {
            if (!state.takeNetheriteScrap(amount)) { sender.sendMessage("§cВ казне только §5" + state.getTreasuryNetheriteScrap() + " 🔩§c."); return; }
            plugin.getStateManager().saveState(state);
            sender.sendMessage("§aИз казны §e" + state.getName() + "§a снято §5" + amount + " 🔩§a. Остаток: §5" + state.getTreasuryNetheriteScrap());
        } else { sender.sendMessage("§cТип: diamond или netherite."); return; }
        log(sender, "ADMIN_TAKE_TREASURY", state.getId(), args[2] + "-" + amount);
    }

    /** /statesadmin settax <государство> <сумма> — принудительно собрать налог */
    private void cmdSetTax(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        sender.sendMessage("§7Для настройки налогов используйте config.yml: §etaxes.province-with-mayor §7и §etaxes.province-no-mayor");
    }

    /** /statesadmin collecttax <государство> — списать налог с казны государства */
    private void cmdCollectTax(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin collecttax <государство>"); return; }

        State state = findState(args[1]);
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        int tax = plugin.getProvinceManager().getProvincesOf(state.getId()).stream()
            .mapToInt(p -> p.getWeeklyTax(plugin)).sum();
        if (tax == 0) { sender.sendMessage("§eУ государства §e" + state.getName() + " §eнет налогооблагаемых провинций."); return; }
        if (!state.takeDiamondOre(tax)) {
            sender.sendMessage("§cВ казне §e" + state.getName() + " §cнедостаточно средств (§b" + state.getTreasuryDiamondOre() + "§c/§b" + tax + " 💎§c).");
        } else {
            plugin.getStateManager().saveState(state);
            sender.sendMessage("§aСобрано §b" + tax + " 💎 §aналога с §e" + state.getName() + "§a. Остаток в казне: §b" + state.getTreasuryDiamondOre());
        }
        log(sender, "ADMIN_COLLECT_TAX", state.getId(), String.valueOf(tax));
    }

    /** /statesadmin setrate <курс> — установить курс обмена на спавне */
    private void cmdSetRate(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin setrate <курс>"); return; }
        try {
            double rate = Double.parseDouble(args[1]);
            if (rate <= 0) { sender.sendMessage("§cКурс должен быть больше 0."); return; }
            plugin.getSpawnManager().setExchangeRate(rate);
            sender.sendMessage("§aКурс обмена установлен: §e1 руда = " + rate + " лом§a.");
            log(sender, "ADMIN_SET_RATE", null, String.valueOf(rate));
        } catch (NumberFormatException e) { sender.sendMessage("§cНеверное число."); }
    }

    /** /statesadmin freerent <rental_id> <недели> — выдать бесплатные недели аренды */
    private void cmdFreeRent(CommandSender sender, String[] args) {
        if (!perm(sender, "economy")) return;
        if (args.length < 3) { sender.sendMessage("§cИспользование: /statesadmin freerent <rental_id> <недели>"); return; }
        var rental = plugin.getSpawnManager().getRental(args[1]);
        if (rental == null) { sender.sendMessage("§cАренда §e" + args[1] + " §cне найдена."); return; }
        try {
            int weeks = Integer.parseInt(args[2]);
            if (weeks <= 0) { sender.sendMessage("§cКол-во недель должно быть больше 0."); return; }
            rental.setFreeWeeks(rental.getFreeWeeks() + weeks);
            plugin.getSpawnManager().saveRental(rental);
            sender.sendMessage("§aАренде §e" + args[1] + "§a выдано §e" + weeks + " §aбесплатных недель (итого: §e" + rental.getFreeWeeks() + "§a).");
            log(sender, "ADMIN_FREE_RENT", args[1], String.valueOf(weeks));
        } catch (NumberFormatException e) { sender.sendMessage("§cНеверное число."); }
    }

    // =========================================================================
    // SPAWN / MISC
    // =========================================================================

    /** /statesadmin setspawnleader <игрок> — назначить главу спавна */
    private void cmdSetSpawnLeader(CommandSender sender, String[] args) {
        if (!perm(sender, "states")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin setspawnleader <игрок>"); return; }
        Player t = Bukkit.getPlayer(args[1]);
        if (t == null) { sender.sendMessage("§cИгрок §e" + args[1] + " §cне онлайн."); return; }
        plugin.getSpawnManager().setSpawnLeaderId(t.getUniqueId());
        sender.sendMessage("§aГлава спавна установлен: §e" + t.getName() + "§a.");
        log(sender, "ADMIN_SET_SPAWN_LEADER", t.getUniqueId().toString(), null);
    }

    // =========================================================================
    // СИНХРОНИЗАЦИЯ
    // =========================================================================

    private void cmdSync(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        sender.sendMessage("§eСинхронизация провинций с BMMarker...");
        plugin.getServer().getGlobalRegionScheduler().run(plugin, task -> {
            plugin.getProvinceManager().syncFromBMMarker();
            sender.sendMessage("§aГотово. Провинций: §e" + plugin.getProvinceManager().getAllProvinces().size());
        });
    }

    private void cmdEvmcDetail(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        if (args.length < 2) { sender.sendMessage("§cИспользование: /statesadmin evmcdetail <провинция>"); return; }
        Province province = findProvince(args[1]);
        if (province == null) { sender.sendMessage("§cПровинция не найдена."); return; }
        if (province.getStateId() != null) {
            State st = plugin.getStateManager().getState(province.getStateId());
            if (st == null) { sender.sendMessage("§cГосударство не найдено в памяти."); return; }
            plugin.getEvmc().updateProvinceDetail(province, st);
            sender.sendMessage("§aDetail обновлён для §e" + province.getName() + " §a(§e" + st.getName() + "§a).");
        } else {
            plugin.getEvmc().resetProvinceToNeutral(province);
            sender.sendMessage("§aDetail сброшен до нейтрального для §e" + province.getName() + "§a.");
        }
    }

    private void cmdEvmcSync(CommandSender sender, String[] args) {
        if (!perm(sender, "provinces")) return;
        sender.sendMessage("§eОбновление Detail всех провинций в EVMC.json...");
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            int updated = 0;
            for (Province p : plugin.getProvinceManager().getAllProvinces()) {
                if (p.getStateId() != null) {
                    State st = plugin.getStateManager().getState(p.getStateId());
                    if (st != null) { plugin.getEvmc().updateProvinceDetail(p, st); updated++; }
                } else {
                    plugin.getEvmc().resetProvinceToNeutral(p); updated++;
                }
            }
            final int fin = updated;
            plugin.getServer().getGlobalRegionScheduler().run(plugin, task ->
                sender.sendMessage("§aГотово. Обновлено: §e" + fin + " §aпровинций."));
        });
    }

    // =========================================================================
    // CONFIRM / CANCEL
    // =========================================================================

    private void cmdConfirm(CommandSender sender) {
        String action = pendingConfirm.remove(sender.getName());
        if (action == null) { sender.sendMessage("§eНет ожидающих подтверждения действий."); return; }
        // Действие уже выполнено в обработчике (deletestate вызывает confirm заново)
        // Поэтому заново вызываем нужный хэндлер через флаг
        String[] parts = action.split(":");
        if (parts[0].equals("deletestate")) {
            State state = plugin.getStateManager().getState(parts[1]);
            if (state == null) { sender.sendMessage("§cГосударство больше не существует."); return; }
            int provinces = plugin.getProvinceManager().getProvinceCountOf(state.getId());
            plugin.getStateManager().deleteState(state);
            sender.sendMessage("§aГосударство §e" + state.getName() + " §aудалено. Провинций освобождено: §e" + provinces + "§a.");
            log(sender, "ADMIN_DELETE_STATE", parts[1], state.getName());
        }
    }

    private void cmdCancel(CommandSender sender) {
        if (pendingConfirm.remove(sender.getName()) != null) {
            sender.sendMessage("§aОперация отменена.");
        } else {
            sender.sendMessage("§eНет ожидающих действий.");
        }
    }

    // =========================================================================
    // HELP
    // =========================================================================

    private void sendHelp(CommandSender sender, String[] args) {
        String section = args.length >= 2 ? args[1].toLowerCase() : "all";
        sender.sendMessage("§6════════ §e/statesadmin §6————————————");
        switch (section) {
            case "provinces" -> {
                sender.sendMessage("§6— §eПРОВИНЦИИ §6(требует §7evropastates.admin.provinces§6)");
                sender.sendMessage("§e/statesadmin register §7[region] [название] §8— зарегистрировать WG-регион");
                sender.sendMessage("§e/statesadmin rename §7<провинция> <новое название>");
                sender.sendMessage("§e/statesadmin claim §7<провинция> <государство> [мэр]");
                sender.sendMessage("§e/statesadmin release §7<провинция> §8— сделать нейтральной");
                sender.sendMessage("§e/statesadmin removefrstate §7<провинция> §8— убрать из государства");
                sender.sendMessage("§e/statesadmin setmayor §7<провинция> <игрок>");
                sender.sendMessage("§e/statesadmin removemayor §7<провинция>");
                sender.sendMessage("§e/statesadmin setcapital §7<государство> <провинция>");
                sender.sendMessage("§e/statesadmin settype §7<провинция> <NEUTRAL|STATE|SEA|SPAWN>");
                sender.sendMessage("§e/statesadmin listprovinces §7[стр] [государство|neutral]");
                sender.sendMessage("§e/statesadmin provinceinfo §7<провинция>");
                sender.sendMessage("§e/statesadmin treasury province §7<провинция> <give|take> <сумма>");
                sender.sendMessage("§e/statesadmin sync §8— синхр. провинций с BMMarker");
                sender.sendMessage("§e/statesadmin evmcdetail §7<провинция>");
                sender.sendMessage("§e/statesadmin evmcsync §8— обновить всё EVMC.json");
            }
            case "states" -> {
                sender.sendMessage("§6— §eГОСУДАРСТВА §6(требует §7evropastates.admin.states§6)");
                sender.sendMessage("§e/statesadmin createstate §7<название> <цвет> [игрок|none]");
                sender.sendMessage("§e/statesadmin deletestate §7<государство> §8— с подтверждением");
                sender.sendMessage("§e/statesadmin renamestate §7<государство> <новое название>");
                sender.sendMessage("§e/statesadmin setcolor §7<государство> <цвет>");
                sender.sendMessage("§e/statesadmin setmotd §7<государство> <текст>");
                sender.sendMessage("§e/statesadmin liststates §7[страница]");
                sender.sendMessage("§e/statesadmin stateinfo §7<государство>");
                sender.sendMessage("§e/statesadmin statestats §8— общая статистика");
                sender.sendMessage("§e/statesadmin setspawnleader §7<игрок>");
            }
            case "members" -> {
                sender.sendMessage("§6— §eУЧАСТНИКИ §6(требует §7evropastates.admin.members§6)");
                sender.sendMessage("§e/statesadmin setleader §7<государство> <игрок> §8— сменить главу");
                sender.sendMessage("§e/statesadmin setdeputy §7<государство> <игрок> §8— назначить/снять зама");
                sender.sendMessage("§e/statesadmin addmember §7<государство> <игрок>");
                sender.sendMessage("§e/statesadmin removemember §7<игрок>");
                sender.sendMessage("§e/statesadmin listmembers §7<государство> [страница]");
            }
            case "economy" -> {
                sender.sendMessage("§6— §eЭКОНОМИКА §6(требует §7evropastates.admin.economy§6)");
                sender.sendMessage("§e/statesadmin give §7<государство> <diamond|netherite> <сумма>");
                sender.sendMessage("§e/statesadmin take §7<государство> <diamond|netherite> <сумма>");
                sender.sendMessage("§e/statesadmin collecttax §7<государство>");
                sender.sendMessage("§e/statesadmin setrate §7<курс>");
                sender.sendMessage("§e/statesadmin freerent §7<rental_id> <недели>");
            }
            default -> {
                sender.sendMessage("§7Разделы помощи:");
                sender.sendMessage("§e/statesadmin help provinces §7— управление провинциями");
                sender.sendMessage("§e/statesadmin help states §7— управление государствами");
                sender.sendMessage("§e/statesadmin help members §7— управление участниками");
                sender.sendMessage("§e/statesadmin help economy §7— экономика и казна");
                sender.sendMessage("§7Команды подтверждения:");
                sender.sendMessage("§e/statesadmin confirm §7| §e/statesadmin cancel");
            }
        }
        sender.sendMessage("§6══════════════════════════════");
    }

    // =========================================================================
    // GUI MENU
    // =========================================================================

    private void openAdminMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            // Console: print stats
            sender.sendMessage("§6=== EvropaStates Admin ===");
            sender.sendMessage("§7Государств: §e" + plugin.getStateManager().getAllStates().size());
            sender.sendMessage("§7Провинций: §e" + plugin.getProvinceManager().getAllProvinces().size());
            long neutral = plugin.getProvinceManager().getAllProvinces().stream().filter(p -> p.getStateId() == null).count();
            sender.sendMessage("§7Нейтральных провинций: §e" + neutral);
            sender.sendMessage("§7Используйте /statesadmin help для списка команд.");
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 54, GuiManager.TAG_ADMIN + "§4⚙ §cAdmin Panel");

        setItem(inv, 10, Material.WRITTEN_BOOK,
            "§6Государства",
            "§7Всего: §f" + plugin.getStateManager().getAllStates().size(),
            "",
            "§e/statesadmin liststates",
            "§e/statesadmin stateinfo <название>",
            "§e/statesadmin createstate ...",
            "§e/statesadmin help states");

        setItem(inv, 12, Material.GRASS_BLOCK,
            "§aПровинции",
            "§7Всего: §f" + plugin.getProvinceManager().getAllProvinces().size(),
            "§7Нейтральных: §f" + plugin.getProvinceManager().getAllProvinces().stream().filter(p -> p.getStateId() == null).count(),
            "",
            "§e/statesadmin listprovinces",
            "§e/statesadmin help provinces");

        setItem(inv, 14, Material.PLAYER_HEAD,
            "§bУчастники",
            "§7Всего в государствах: §f" + plugin.getStateManager().getAllStates().stream().mapToInt(s -> s.getAllMembers().size()).sum(),
            "",
            "§e/statesadmin listmembers <государство>",
            "§e/statesadmin help members");

        setItem(inv, 16, Material.GOLD_BLOCK,
            "§6Экономика",
            "§7Казна спавна: §f" + plugin.getSpawnManager().getSpawnTreasury() + " 💎",
            "§7Курс: §f1 руда = " + plugin.getSpawnManager().getExchangeRate() + " лом",
            "",
            "§e/statesadmin help economy");

        setItem(inv, 28, Material.BLUE_WOOL,
            "§9Морские территории",
            "§7Всего: §f" + plugin.getSeaTerritoryManager().getAllTerritories().size());

        setItem(inv, 30, Material.CLOCK,
            "§eСинхронизация",
            "§e/statesadmin sync §7— BMMarker → провинции",
            "§e/statesadmin evmcsync §7— обновить EVMC.json");

        setItem(inv, 32, Material.BOOK,
            "§7Помощь",
            "§e/statesadmin help §7— список команд");

        // Быстрая статистика по топ-3 государств
        List<State> top = new ArrayList<>(plugin.getStateManager().getAllStates());
        top.sort((a, b) -> Integer.compare(
            plugin.getProvinceManager().getProvinceCountOf(b.getId()),
            plugin.getProvinceManager().getProvinceCountOf(a.getId())));
        StringBuilder topLine = new StringBuilder("§7Топ: ");
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            State s = top.get(i);
            topLine.append(s.getColor()).append(s.getName()).append("§7(")
                   .append(plugin.getProvinceManager().getProvinceCountOf(s.getId())).append(") ");
        }
        setItem(inv, 49, Material.MAP,
            "§eТоп государств по провинциям",
            topLine.toString());

        player.openInventory(inv);
    }

    // =========================================================================
    // TAB COMPLETION
    // =========================================================================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!hasAnyAdminPerm(sender)) return Collections.emptyList();

        if (args.length == 1) {
            return List.of(
                "register", "rename", "removefrstate", "setmayor", "removemayor", "setcapital",
                "claim", "release", "settype", "listprovinces", "provinceinfo", "treasury",
                "createstate", "deletestate", "renamestate", "setleader", "setdeputy",
                "addmember", "removemember", "setmotd", "setcolor", "listmembers", "stateinfo",
                "liststates", "statestats", "give", "take", "collecttax", "setrate", "freerent",
                "setspawnleader", "sync", "evmcdetail", "evmcsync", "confirm", "cancel",
                "help"
            ).stream().filter(s -> s.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        }

        String sub = args[0].toLowerCase();

        // Province name as 2nd arg
        if (List.of("rename", "removefrstate", "removemayor", "setmayor", "release",
                    "settype", "provinceinfo", "evmcdetail").contains(sub) && args.length == 2) {
            return plugin.getProvinceManager().getAllProvinces().stream()
                .map(Province::getName)
                .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                .sorted().collect(Collectors.toList());
        }

        // State name as 2nd arg
        if (List.of("deletestate", "renamestate", "setleader", "setdeputy", "addmember",
                    "setmotd", "setcolor", "listmembers", "stateinfo", "give", "take",
                    "collecttax", "setcapital").contains(sub) && args.length == 2) {
            return plugin.getStateManager().getAllStates().stream()
                .map(State::getName)
                .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                .sorted().collect(Collectors.toList());
        }

        // claim: province 2nd, state 3rd
        if (sub.equals("claim")) {
            if (args.length == 2) {
                return plugin.getProvinceManager().getAllProvinces().stream()
                    .map(Province::getName).filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase())).sorted().collect(Collectors.toList());
            }
            if (args.length == 3) {
                return plugin.getStateManager().getAllStates().stream()
                    .map(State::getName).filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase())).sorted().collect(Collectors.toList());
            }
        }

        // setcapital: state 2nd, province 3rd (only owned by that state)
        if (sub.equals("setcapital") && args.length == 3) {
            State st = findState(args[1]);
            if (st != null) {
                return plugin.getProvinceManager().getProvincesOf(st.getId()).stream()
                    .map(Province::getName).filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase())).sorted().collect(Collectors.toList());
            }
        }

        // setmayor: province 2nd, player 3rd
        if (sub.equals("setmayor") && args.length == 3) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName).filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase())).sorted().collect(Collectors.toList());
        }

        // give/take 3rd arg
        if ((sub.equals("give") || sub.equals("take")) && args.length == 3) {
            return List.of("diamond", "netherite").stream().filter(s -> s.startsWith(args[2].toLowerCase())).collect(Collectors.toList());
        }

        // settype 3rd arg
        if (sub.equals("settype") && args.length == 3) {
            return Arrays.stream(Province.Type.values()).map(Enum::name)
                .filter(s -> s.startsWith(args[2].toUpperCase())).collect(Collectors.toList());
        }

        // setcolor 3rd arg
        if (sub.equals("setcolor") && args.length == 3) {
            return List.of("RED","BLUE","GREEN","GOLD","AQUA","LIGHT_PURPLE","YELLOW","WHITE","GRAY","DARK_RED","DARK_BLUE","DARK_GREEN","DARK_AQUA","DARK_PURPLE","DARK_GRAY")
                .stream().filter(s -> s.startsWith(args[2].toUpperCase())).collect(Collectors.toList());
        }

        // createstate 3rd arg (color)
        if (sub.equals("createstate") && args.length == 3) {
            return List.of("RED","BLUE","GREEN","GOLD","AQUA","LIGHT_PURPLE","YELLOW","WHITE","GRAY","DARK_RED","DARK_BLUE","DARK_GREEN","DARK_AQUA","DARK_PURPLE","DARK_GRAY")
                .stream().filter(s -> s.startsWith(args[2].toUpperCase())).collect(Collectors.toList());
        }

        // Player names for member management
        if (List.of("setleader","setdeputy","addmember","removemember","setspawnleader").contains(sub)
                && (args.length == 2 || args.length == 3)) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName).filter(n -> n.toLowerCase().startsWith(args[args.length - 1].toLowerCase())).sorted().collect(Collectors.toList());
        }

        // help sections
        if (sub.equals("help") && args.length == 2) {
            return List.of("provinces","states","members","economy").stream()
                .filter(s -> s.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        }

        // treasury: province as 3rd, give/take as 4th
        if (sub.equals("treasury") && args.length == 2) return List.of("province");
        if (sub.equals("treasury") && args.length == 3) {
            return plugin.getProvinceManager().getAllProvinces().stream()
                .map(Province::getName).filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase())).sorted().collect(Collectors.toList());
        }
        if (sub.equals("treasury") && args.length == 4) return List.of("give","take");

        return Collections.emptyList();
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private Province findProvince(String input) {
        Province p = plugin.getProvinceManager().getProvince(input);
        if (p != null) return p;
        p = plugin.getProvinceManager().getProvinceByName(input);
        if (p != null) return p;
        return plugin.getProvinceManager().getProvinceByRegion(input);
    }

    private State findState(String input) {
        State s = plugin.getStateManager().getState(input);
        if (s != null) return s;
        return plugin.getStateManager().getStateByName(input);
    }

    private String getStateName(String stateId) {
        if (stateId == null) return "нейтральная";
        State s = plugin.getStateManager().getState(stateId);
        return s != null ? s.getName() : "?";
    }

    private String getMayorName(Province province) {
        if (province.getMayorId() == null) return "нет";
        OfflinePlayer op = Bukkit.getOfflinePlayer(province.getMayorId());
        return op.getName() != null ? op.getName() : province.getMayorId().toString().substring(0, 8);
    }

    private String getPlayerName(UUID uuid) {
        if (uuid == null) return "нет";
        if (uuid.equals(new UUID(0L, 0L))) return "(нет главы)";
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        return op.getName() != null ? op.getName() : uuid.toString().substring(0, 8);
    }

    /** Проверяет наличие суб-пермишина или полного admin. */
    private boolean perm(CommandSender sender, String sub) {
        if (sender.hasPermission("evropastates.admin")) return true;
        String node = "evropastates.admin." + sub;
        if (sender.hasPermission(node)) return true;
        sender.sendMessage("§cНедостаточно прав. Требуется: §e" + node);
        return false;
    }

    private boolean hasAnyAdminPerm(CommandSender sender) {
        return sender.hasPermission("evropastates.admin")
            || sender.hasPermission("evropastates.admin.provinces")
            || sender.hasPermission("evropastates.admin.states")
            || sender.hasPermission("evropastates.admin.members")
            || sender.hasPermission("evropastates.admin.economy")
            || sender.hasPermission("evropastates.admin.view");
    }

    private void log(CommandSender sender, String action, String targetId, String detail) {
        String who = sender instanceof Player p ? p.getUniqueId().toString() : "console";
        plugin.getDatabase().log(who, action, targetId, detail);
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return def; }
    }

    private String chatColorToHex(ChatColor color) {
        return switch (color) {
            case BLACK -> "#000000"; case DARK_BLUE -> "#0000AA"; case DARK_GREEN -> "#00AA00";
            case DARK_AQUA -> "#00AAAA"; case DARK_RED -> "#AA0000"; case DARK_PURPLE -> "#AA00AA";
            case GOLD -> "#FFAA00"; case GRAY -> "#AAAAAA"; case DARK_GRAY -> "#555555";
            case BLUE -> "#5555FF"; case GREEN -> "#55FF55"; case AQUA -> "#55FFFF";
            case RED -> "#FF5555"; case LIGHT_PURPLE -> "#FF55FF"; case YELLOW -> "#FFFF55";
            case WHITE -> "#FFFFFF"; default -> "#FFFFFF";
        };
    }

    private void setItem(Inventory inv, int slot, Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        inv.setItem(slot, item);
    }
}
