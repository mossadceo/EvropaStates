package me.evropa.states.commands;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.State;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.UUID;

public class StateChatCommand implements CommandExecutor {
    private final EvropaStates plugin;
    public StateChatCommand(EvropaStates plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cТолько игроки."); return true; }
        State state = plugin.getStateManager().getStateOf(player.getUniqueId());
        if (state == null) { player.sendMessage("§cВы не в государстве."); return true; }
        if (args.length == 0) { player.sendMessage("§cИспользование: /sc <сообщение>"); return true; }

        String msg = String.join(" ", args);
        String formatted = "§9[" + state.getName() + "] §f" + player.getName() + "§7: §b" + msg;
        for (UUID uuid : state.getAllMembers()) {
            Player m = plugin.getServer().getPlayer(uuid);
            if (m != null) m.sendMessage(formatted);
        }
        return true;
    }
}
