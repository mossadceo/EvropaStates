package me.evropa.states.integrations;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.State;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.PrefixNode;

import java.util.UUID;

public class LuckPermsIntegration {

    private final EvropaStates plugin;
    private LuckPerms api;

    public LuckPermsIntegration(EvropaStates plugin) {
        this.plugin = plugin;
        try {
            api = LuckPermsProvider.get();
        } catch (Exception e) {
            plugin.getLogger().warning("LuckPerms not available!");
        }
    }

    public void updatePlayer(UUID uuid, State state) {
        if (api == null) return;
        api.getUserManager().loadUser(uuid).thenAcceptAsync(user -> {
            if (user == null) return;
            removeAllStatePrefixes(user);
            String prefix = state.getRolePrefix(uuid);
            // Priority 100 so it sits above other prefixes
            user.data().add(PrefixNode.builder(prefix, 100).build());
            api.getUserManager().saveUser(user);
        });
    }

    public void removeStatePrefix(UUID uuid) {
        if (api == null) return;
        api.getUserManager().loadUser(uuid).thenAcceptAsync(user -> {
            if (user == null) return;
            removeAllStatePrefixes(user);
            api.getUserManager().saveUser(user);
        });
    }

    private void removeAllStatePrefixes(User user) {
        user.data().clear(NodeType.PREFIX.predicate(n -> n.getPriority() == 100));
    }
}