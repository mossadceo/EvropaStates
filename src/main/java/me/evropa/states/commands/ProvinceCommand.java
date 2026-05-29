package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import me.evropa.states.utils.CurrencyUtil;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public class ProvinceCommand implements CommandExecutor {

    private final EvropaStates plugin;

    public ProvinceCommand(EvropaStates plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return true; }
        if (args.length == 0) { sendHelp(player); return true; }

        switch (args[0].toLowerCase()) {
            case "claim" -> handleClaim(player);
            case "menu" -> handleMenu(player);
            default -> sendHelp(player);
        }
        return true;
    }

    private void handleClaim(Player player) {
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return; }

        boolean canClaim = state.isLeader(player.getUniqueId()) ||
            state.isDeputy(player.getUniqueId()) ||
            (state.isMayorsCanClaim() && isMayor(player, state));
        if (!canClaim) { player.sendMessage("§cНет прав для захвата провинций."); return; }

        Province province = plugin.getProvinceManager().getProvinceAt(player.getLocation());
        if (province == null) { player.sendMessage("§cВы не находитесь ни в одной провинции."); return; }
        if (province.getType() != Province.Type.NEUTRAL) {
            player.sendMessage("§cЭта провинция не нейтральная."); return;
        }

        int cost = plugin.getConfig().getInt("prices.claim-province", 30);
        if (!CurrencyUtil.takeDiamondOre(player, cost)) {
            player.sendMessage("§cНедостаточно алмазной руды. Нужно §e" + cost + "§c."); return;
        }

        if (!plugin.getProvinceManager().claimProvince(province, state, null)) {
            CurrencyUtil.giveDiamondOre(player, cost);
            player.sendMessage("§cПровинция уже занята или недоступна. Руда возвращена.");
            return;
        }
        player.sendMessage("§aПровинция §e" + province.getName() + " §aзахвачена! Списано §e" + cost + " §aалмазной руды.");

        // Notify state members
        for (java.util.UUID uuid : state.getAllMembers()) {
            Player m = plugin.getServer().getPlayer(uuid);
            if (m != null && !m.equals(player)) {
                m.sendMessage("§6Государство расширилось! Захвачена провинция §e" + province.getName() + "§6.");
            }
        }
    }

    private void handleMenu(Player player) {
        Province province = plugin.getProvinceManager().getProvinceAt(player.getLocation());
        if (province == null) { player.sendMessage("§cВы не находитесь ни в одной провинции."); return; }
        plugin.getGuiManager().openProvinceMenu(player, province);
    }

    private boolean isMayor(Player player, State state) {
        return plugin.getProvinceManager().getProvincesOf(state.getId()).stream()
            .anyMatch(p -> player.getUniqueId().equals(p.getMayorId()));
    }

    private void sendHelp(Player player) {
        player.sendMessage("§6=== Команды провинций ===");
        player.sendMessage("§e/province claim §7— занять нейтральную провинцию");
        player.sendMessage("§e/province menu §7— меню управления провинцией");
    }
}
