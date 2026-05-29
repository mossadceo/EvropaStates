package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.listeners.ChatListener;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import me.evropa.states.utils.CurrencyUtil;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import java.util.stream.Collectors;
import org.bukkit.entity.Player;

import java.util.*;

public class StateCommand implements CommandExecutor, TabCompleter {

    private final EvropaStates plugin;

    public StateCommand(EvropaStates plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            // /state без аргументов → открыть меню (или помощь для не-игроков)
            if (sender instanceof Player player) {
                plugin.getGuiManager().openStateMenu(player);
            } else {
                sendHelp(sender);
            }
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "help" -> sendHelp(sender);
            case "create" -> handleCreate(sender);
            case "menu" -> handleMenu(sender);
            case "invite" -> handleInvite(sender, args);
            case "kick" -> handleKick(sender, args);
            case "accept" -> handleAccept(sender);
            case "decline" -> handleDecline(sender);
            case "leave" -> handleLeave(sender);
            case "rename" -> handleRename(sender, args);
            case "disband" -> handleDisband(sender);
            case "transfer" -> handleTransfer(sender, args);
            case "promote" -> handlePromote(sender, args);
            case "demote" -> handleDemote(sender, args);
            case "balance" -> handleBalance(sender, args);
            case "online" -> handleOnline(sender);
            case "list" -> handleList(sender);
            case "members" -> handleMembers(sender, args);
            case "top" -> handleTop(sender, args);
            case "tax" -> {
                if (args.length > 1 && args[1].equalsIgnoreCase("info")) handleTaxInfo(sender);
                else sendHelp(sender);
            }
            case "motd" -> handleMotd(sender, args);
            case "setmotd" -> handleSetMotd(sender, args);
            case "pvp" -> handlePvp(sender, args);
            default -> sendHelp(sender);
        }
        return true;
    }

    // =================== HANDLERS ===================

    private void handleCreate(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        if (!player.hasPermission("evropastates.state.create")) {
            player.sendMessage("§cНет разрешения."); GuiManager.playError(player); return;
        }
        if (plugin.getStateManager().isInState(player.getUniqueId())) {
            player.sendMessage("§cВы уже состоите в государстве."); GuiManager.playError(player); return;
        }
        // Открываем GUI подтверждения — списание и создание происходят там
        new me.evropa.states.gui.StateCreateGui(plugin).open(player);
    }

    private void handleMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        plugin.getGuiManager().openStateMenu(player);
    }

    private void handleInvite(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (!canManageMembers(player, state)) { player.sendMessage("§cНет прав."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state invite <игрок>"); return; }

        Player target = plugin.getServer().getPlayer(args[1]);
        if (target == null) { player.sendMessage("§cИгрок не найден."); return; }
        if (plugin.getStateManager().isInState(target.getUniqueId())) {
            player.sendMessage("§cИгрок уже в государстве."); return;
        }

        // Store invite
        setInvite(target.getUniqueId(), state.getId(), player.getUniqueId());
        player.sendMessage("§aПриглашение отправлено игроку §e" + target.getName() + "§a.");
        GuiManager.playSuccess(player);
        // Кликабельное сообщение
        var invMsg = net.kyori.adventure.text.Component.text("§6Вас пригласили в государство §e" + state.getName() + "§6! ")
            .append(net.kyori.adventure.text.Component.text("§a§l[ПРИНЯТЬ]")
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/state accept")))
            .append(net.kyori.adventure.text.Component.text(" "))
            .append(net.kyori.adventure.text.Component.text("§c§l[ОТКЛОНИТЬ]")
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/state decline")));
        target.sendMessage(invMsg);
        GuiManager.playInvite(target);
    }

    private void handleKick(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (!canManageMembers(player, state)) { player.sendMessage("§cНет прав."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state kick <игрок>"); return; }

        OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[1]);
        if (!state.isMember(target.getUniqueId())) {
            player.sendMessage("§cЭтот игрок не в вашем государстве."); return;
        }
        if (state.isLeader(target.getUniqueId())) {
            player.sendMessage("§cНельзя исключить главу государства."); return;
        }

        plugin.getStateManager().removeMember(state, target.getUniqueId());
        player.sendMessage("§aИгрок §e" + target.getName() + " §aисключён.");
        Player online = plugin.getServer().getPlayer(target.getUniqueId());
        if (online != null) {
            online.sendMessage("§cВас исключили из государства §e" + state.getName() + "§c.");
            GuiManager.playError(online);
        }
    }

    private void handleAccept(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        String stateId = getInvite(player.getUniqueId());
        if (stateId == null) { player.sendMessage("§cУ вас нет приглашений."); return; }
        State state = plugin.getStateManager().getState(stateId);
        if (state == null) { player.sendMessage("§cГосударство не найдено."); clearInvite(player.getUniqueId()); return; }
        UUID inviterId = getInviter(player.getUniqueId());
        clearInvite(player.getUniqueId());
        plugin.getStateManager().addMember(state, player.getUniqueId());
        player.sendMessage("§aВы вступили в государство §e" + state.getName() + "§a!");
        GuiManager.playSuccess(player);
        // Уведомить отправителя приглашения
        if (inviterId != null) {
            Player inviter = plugin.getServer().getPlayer(inviterId);
            if (inviter != null) {
                inviter.sendMessage("§a" + player.getName() + " §aпринял(а) приглашение в §e" + state.getName() + "§a!");
                GuiManager.playSuccess(inviter);
            }
        }
    }

    private void handleDecline(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        UUID inviterId = getInviter(player.getUniqueId());
        String declinedStateId = getInvite(player.getUniqueId());
        clearInvite(player.getUniqueId());
        player.sendMessage("§7Приглашение отклонено.");
        // Уведомить отправителя
        if (inviterId != null) {
            Player inviter = plugin.getServer().getPlayer(inviterId);
            if (inviter != null) {
                String stName = declinedStateId != null && plugin.getStateManager().getState(declinedStateId) != null
                    ? plugin.getStateManager().getState(declinedStateId).getName() : "государство";
                inviter.sendMessage("§c" + player.getName() + " §cотклонил(а) приглашение в §e" + stName + "§c.");
                GuiManager.playError(inviter);
            }
        }
    }

    private void handleLeave(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (state.isLeader(player.getUniqueId())) {
            player.sendMessage("§cГлава не может покинуть государство. Передайте лидерство или расформируйте."); return;
        }
        plugin.getStateManager().removeMember(state, player.getUniqueId());
        player.sendMessage("§cВы покинули государство §e" + state.getName() + "§c.");
        GuiManager.playSuccess(player);
    }

    private void handleRename(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (!canRename(player, state)) { player.sendMessage("§cНет прав."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state rename <название>"); return; }
        String newName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (newName.length() > 20) { player.sendMessage("§cНазвание слишком длинное (макс. 20 символов)."); return; }
        if (plugin.getStateManager().getStateByName(newName) != null) {
            player.sendMessage("§cГосударство с названием §e" + newName + " §cуже существует.");
            GuiManager.playError(player); return;
        }
        state.setName(newName);
        plugin.getStateManager().saveState(state);
        plugin.getLuckPerms().updatePlayer(player.getUniqueId(), state);
        player.sendMessage("§aНазвание государства изменено на §e" + newName + "§a.");
        plugin.getDatabase().log(player.getUniqueId().toString(), "RENAME_STATE", state.getId(), newName);
    }

    private void handleDisband(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (!state.isLeader(player.getUniqueId())) {
            player.sendMessage("§cТолько глава может расформировать государство.");
            me.evropa.states.gui.GuiManager.playError(player); return;
        }
        player.closeInventory();
        me.evropa.states.listeners.ChatListener.awaitingInput.put(
            player.getUniqueId(), new Object[]{"state_disband_confirm", state});
        player.sendMessage("§8§m                                        ");
        player.sendMessage("§c  ⚠ Расформирование государства §e" + state.getName());
        player.sendMessage("§8§m                                        ");
        player.sendMessage("§7  Введите §eназвание государства §7для подтверждения:");
        player.sendMessage("§e  " + state.getName());
        player.sendMessage("§7  Введите §7cancel §7для отмены");
        player.sendMessage("§8§m                                        ");
    }

    private void handleTransfer(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        if (!state.isLeader(player.getUniqueId())) { player.sendMessage("§cТолько глава."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state transfer <игрок>"); return; }
        OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[1]);
        if (!state.isMember(target.getUniqueId())) { player.sendMessage("§cИгрок не в государстве."); return; }
        plugin.getStateManager().transferLeadership(state, target.getUniqueId());
        player.sendMessage("§aЛидерство передано §e" + target.getName() + "§a.");
        Player online = plugin.getServer().getPlayer(target.getUniqueId());
        if (online != null) online.sendMessage("§aВы стали главой государства §e" + state.getName() + "§a!");
    }

    private void handlePromote(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null || !state.isLeader(player.getUniqueId())) { player.sendMessage("§cТолько глава."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state promote <игрок>"); return; }
        OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[1]);
        if (!state.getMembers().contains(target.getUniqueId())) { player.sendMessage("§cИгрок не является рядовым участником."); return; }
        plugin.getStateManager().promoteToDeputy(state, target.getUniqueId());
        player.sendMessage("§a" + target.getName() + " назначен заместителем.");
        Player onlineTarget = plugin.getServer().getPlayer(target.getUniqueId());
        if (onlineTarget != null) {
            onlineTarget.sendMessage("§aВы назначены §bзаместителем §aгосударства §e" + state.getName() + "§a!");
            GuiManager.playSuccess(onlineTarget);
        }
    }

    private void handleDemote(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null || !state.isLeader(player.getUniqueId())) { player.sendMessage("§cТолько глава."); return; }
        if (args.length < 2) { player.sendMessage("§cИспользование: /state demote <игрок>"); return; }
        OfflinePlayer target = plugin.getServer().getOfflinePlayer(args[1]);
        if (!state.getDeputies().contains(target.getUniqueId())) { player.sendMessage("§cИгрок не заместитель."); return; }
        plugin.getStateManager().demoteDeputy(state, target.getUniqueId());
        player.sendMessage("§a" + target.getName() + " разжалован до рядового жителя.");
        Player onlineTarget = plugin.getServer().getPlayer(target.getUniqueId());
        if (onlineTarget != null) {
            onlineTarget.sendMessage("§cВы разжалованы до §7рядового жителя §cгосударства §e" + state.getName() + "§c.");
            GuiManager.playError(onlineTarget);
        }
    }

    private void handleBalance(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }

        var balanceGui = new me.evropa.states.gui.BalanceGui(plugin);

        if (args.length < 2) {
            // /state balance → главное меню
            balanceGui.openMain(player, state);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "add" -> balanceGui.openAddType(player, state);
            case "remove" -> {
                if (!state.isPrivileged(player.getUniqueId())) {
                    player.sendMessage("§cТолько глава и замы могут снимать из казны.");
                    GuiManager.playError(player); return;
                }
                balanceGui.openRemoveType(player, state);
            }
            default -> balanceGui.openMain(player, state);
        }
    }


    private void handleOnline(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        List<String> online = new ArrayList<>();
        for (UUID uuid : state.getAllMembers()) {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p != null) online.add(p.getName());
        }
        player.sendMessage("§6Онлайн (" + online.size() + "): §f" + String.join(", ", online));
    }

    private void handleList(CommandSender sender) {
        sender.sendMessage("§6=== Список государств ===");
        for (State s : plugin.getStateManager().getAllStates()) {
            int provinces = plugin.getProvinceManager().getProvinceCountOf(s.getId());
            sender.sendMessage(s.getColor() + s.getName() + " §7— §f" +
                s.getAllMembers().size() + " §7жителей, §f" + provinces + " §7провинций");
        }
    }

    private void handleMembers(CommandSender sender, String[] args) {
        State state;
        if (args.length >= 2) {
            state = plugin.getStateManager().getStateByName(args[1]);
            if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        } else if (sender instanceof Player player) {
            state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        } else { sender.sendMessage("§cУкажите название государства."); return; }

        sender.sendMessage("§6=== " + state.getName() + " ===");
        sender.sendMessage("§7Глава: §f" + getName(state.getLeader()));
        if (!state.getDeputies().isEmpty()) {
            List<String> deps = state.getDeputies().stream().map(this::getName).toList();
            sender.sendMessage("§7Заместители: §f" + String.join(", ", deps));
        }
        List<String> members = state.getMembers().stream().map(this::getName).toList();
        sender.sendMessage("§7Жители: §f" + String.join(", ", members));
    }

    private void handleTop(CommandSender sender, String[] args) {
        String type = args.length >= 2 ? args[1].toLowerCase() : "provinces";
        List<State> top;
        String label;
        switch (type) {
            case "members", "players" -> { top = plugin.getStateManager().getTopByMembers(); label = "по игрокам"; }
            case "treasury", "balance" -> { top = plugin.getStateManager().getTopByTreasury(); label = "по казне"; }
            case "online" -> { top = plugin.getStateManager().getTopByOnline(); label = "по онлайну"; }
            default -> { top = plugin.getStateManager().getTopByProvinces(); label = "по провинциям"; }
        }
        sender.sendMessage("§6=== Топ государств " + label + " ===");
        int rank = 1;
        for (State s : top.subList(0, Math.min(10, top.size()))) {
            String value = switch (type) {
                case "members", "players" -> s.getAllMembers().size() + " игроков";
                case "treasury", "balance" -> plugin.getProvinceManager().getTotalTreasuryOf(s.getId()) + " 💎";
                case "online" -> (int) s.getAllMembers().stream()
                    .filter(u -> plugin.getServer().getPlayer(u) != null).count() + " онлайн";
                default -> plugin.getProvinceManager().getProvinceCountOf(s.getId()) + " провинций";
            };
            sender.sendMessage("§7" + rank + ". " + s.getColor() + s.getName() + " §7— §f" + value);
            rank++;
        }
    }

    private void handleTaxInfo(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        plugin.getGuiManager().openTaxInfoGui(player, state);
    }

    private void handleMotd(CommandSender sender, String[] args) {
        // /state motd               — показать свой MOTD
        // /state motd set <текст>   — установить MOTD
        // /state motd <государство> — показать MOTD государства
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }

        if (args.length >= 2 && args[1].equalsIgnoreCase("set")) {
            State state = plugin.getStateManager().getStateOf(player.getUniqueId());
            if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
            boolean canSet = state.isLeader(player.getUniqueId()) ||
                (state.isDeputy(player.getUniqueId()) && state.isMayorsCanSetMotd());
            if (!canSet) { player.sendMessage("§cНет прав."); GuiManager.playError(player); return; }
            if (args.length < 3) {
                player.closeInventory();
                ChatListener.awaitingInput.put(player.getUniqueId(), new Object[]{"state_setmotd", state});
                player.sendMessage("§6Введите MOTD (макс 96 симв.) или §7reset §6для сброса:");
            } else {
                String text = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
                if (text.length() > 96) { player.sendMessage("§cМакс 96 символов."); return; }
                state.setMotd(ChatColor.translateAlternateColorCodes('&', text));
                plugin.getStateManager().saveState(state);
                player.sendMessage("§aMOTD изменён: §f" + state.getMotd());
                GuiManager.playSuccess(player);
            }
            return;
        }

        State state;
        if (args.length >= 2) {
            state = plugin.getStateManager().getStateByName(args[1]);
        } else {
            state = plugin.getStateManager().getStateOf(player.getUniqueId());
        }
        if (state == null) { sender.sendMessage("§cГосударство не найдено."); return; }
        sender.sendMessage("§6MOTD §e" + state.getName() + "§6: §f"
            + (state.getMotd().isEmpty() ? "§7Не задан" : state.getMotd()));
    }

    private void handleSetMotd(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }
        boolean canSet = state.isLeader(player.getUniqueId()) ||
            (state.isDeputy(player.getUniqueId()) && state.isMayorsCanSetMotd());
        if (!canSet) { player.sendMessage("§cНет прав."); return; }
        if (args.length < 2) { state.setMotd(""); } else {
            state.setMotd(ChatColor.translateAlternateColorCodes('&',
                String.join(" ", Arrays.copyOfRange(args, 1, args.length))));
        }
        plugin.getStateManager().saveState(state);
        player.sendMessage("§aMOTD обновлён.");
    }

    private void handlePvp(CommandSender sender, String[] args) {
        // PvP toggling is noted as controlled by plugin rules (not technical disabling per docs)
        // This command informs about the current PvP rules
        sender.sendMessage("§6PvP статус определяется типом провинции:");
        sender.sendMessage("§7Нейтральная — §cразрешён§7, Государство — §aзапрещён");
        sender.sendMessage("§7⚠ PvP контролируется правилами сервера, не технически.");
    }

    // =================== HELPERS ===================

    private boolean canManageMembers(Player player, State state) {
        if (state.isPrivileged(player.getUniqueId())) return true;
        Province province = plugin.getProvinceManager().getProvincesOf(state.getId()).stream()
            .filter(p -> player.getUniqueId().equals(p.getMayorId())).findFirst().orElse(null);
        return province != null && state.isMayorsCanInviteKick();
    }

    private boolean canRename(Player player, State state) {
        if (state.isLeader(player.getUniqueId())) return true;
        Province province = plugin.getProvinceManager().getProvincesOf(state.getId()).stream()
            .filter(p -> player.getUniqueId().equals(p.getMayorId())).findFirst().orElse(null);
        return province != null && state.isMayorsCanRename();
    }

    private String getName(UUID uuid) {
        OfflinePlayer p = plugin.getServer().getOfflinePlayer(uuid);
        return p.getName() != null ? p.getName() : uuid.toString().substring(0, 8);
    }

    // Simple in-memory invite store (could be moved to DB)
    // {playerUUID -> [stateId, inviterUUID]}
    private final Map<UUID, String[]> pendingInvites = new HashMap<>();
    private void setInvite(UUID uuid, String stateId, UUID inviter) { pendingInvites.put(uuid, new String[]{stateId, inviter.toString()}); }
    private String getInvite(UUID uuid) { String[] d = pendingInvites.get(uuid); return d != null ? d[0] : null; }
    private UUID getInviter(UUID uuid) { String[] d = pendingInvites.get(uuid); return d != null && d[1] != null ? UUID.fromString(d[1]) : null; }
    private void clearInvite(UUID uuid) { pendingInvites.remove(uuid); }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6=== EVROPA STATES — Команды ===");
        sender.sendMessage("§e/state create §7— создать государство");
        sender.sendMessage("§e/state menu §7— меню управления");
        sender.sendMessage("§e/state invite <игрок> §7— пригласить");
        sender.sendMessage("§e/state kick <игрок> §7— исключить");
        sender.sendMessage("§e/state accept/decline §7— принять/отклонить приглашение");
        sender.sendMessage("§e/state leave §7— покинуть");
        sender.sendMessage("§e/state rename <название> §7— переименовать");
        sender.sendMessage("§e/state disband §7— расформировать");
        sender.sendMessage("§e/state transfer <игрок> §7— передать лидерство");
        sender.sendMessage("§e/state promote/demote <игрок> §7— назначить/разжаловать зама");
        sender.sendMessage("§e/state balance check/add/take §7— казна");
        sender.sendMessage("§e/state online §7— онлайн участники");
        sender.sendMessage("§e/state list §7— список государств");
        sender.sendMessage("§e/state members [государство] §7— список участников");
        sender.sendMessage("§e/state top [provinces|players|treasury|online] §7— рейтинг");
        sender.sendMessage("§e/state tax info §7— налоговая информация");
        sender.sendMessage("§e/state motd [государство] §7— показать MOTD");
        sender.sendMessage("§e/state setmotd <текст> §7— изменить MOTD");
    }
    // =================== TAB COMPLETE ===================

    @Override
    public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            java.util.List<String> subs = java.util.Arrays.asList(
                "help", "create", "menu", "invite", "kick", "accept", "decline",
                "leave", "rename", "disband", "transfer", "promote", "demote",
                "balance", "online", "list", "members", "top", "tax", "motd", "setmotd"
            );
            String partial = args[0].toLowerCase();
            return subs.stream()
                .filter(s -> s.startsWith(partial))
                .collect(Collectors.toList());
        }
        if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "top" -> { return java.util.Arrays.asList("provinces", "players", "treasury", "online"); }
                case "balance" -> { return java.util.Arrays.asList("add", "remove"); }
                case "tax" -> { return java.util.Arrays.asList("info"); }
                case "invite", "kick", "transfer", "promote", "demote" -> {
                    return sender.getServer().getOnlinePlayers().stream()
                        .map(p -> p.getName()).collect(Collectors.toList());
                }
            }
        }
        return java.util.Collections.emptyList();
    }

}