package me.evropa.states.integrations;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.State;
import org.bukkit.Bukkit;

import java.util.UUID;

public class DiscordIntegration {

    private final EvropaStates plugin;
    private boolean enabled = false;

    public DiscordIntegration(EvropaStates plugin) {
        this.plugin = plugin;
        // Проверяем что DiscordSRV реально загружен И активен
        try {
            var p = Bukkit.getPluginManager().getPlugin("DiscordSRV");
            if (p != null && p.isEnabled()) {
                // Проверяем что JDA доступна (бот подключён)
                var discord = Class.forName("github.scarsz.discordsrv.DiscordSRV");
                var getPlugin = discord.getMethod("getPlugin");
                var instance = getPlugin.invoke(null);
                var getJda = instance.getClass().getMethod("getJda");
                var jda = getJda.invoke(instance);
                enabled = jda != null && plugin.getConfig().getBoolean("discord.enabled", true);
            }
        } catch (Exception e) {
            enabled = false;
        }
        if (enabled) plugin.getLogger().info("Discord интеграция активна.");
        else plugin.getLogger().info("Discord интеграция отключена (нет токена или плагина).");
    }

    public void onStateCreated(State state) {
        if (!enabled) return;
        try {
            var discord = getDiscordSRV();
            if (discord == null) return;
            var guild = getMainGuild(discord);
            if (guild == null) return;
            String prefix = plugin.getConfig().getString("discord.state-role-prefix", "[STATE] ");
            guild.getClass().getMethod("createRole").invoke(guild);
            logToDiscord(discord, "Создано государство: **" + state.getName() + "**");
        } catch (Exception e) {
            plugin.getLogger().warning("Discord error: " + e.getMessage());
        }
    }

    public void onStateDeleted(State state) {
        if (!enabled) return;
        try {
            var discord = getDiscordSRV();
            if (discord == null) return;
            logToDiscord(discord, "Расформировано государство: **" + state.getName() + "**");
        } catch (Exception e) {
            plugin.getLogger().warning("Discord error: " + e.getMessage());
        }
    }

    public void syncRoles(State state) {
        // Синхронизация ролей — только если Discord реально работает
        if (!enabled) return;
    }

    private Object getDiscordSRV() {
        try {
            var cls = Class.forName("github.scarsz.discordsrv.DiscordSRV");
            return cls.getMethod("getPlugin").invoke(null);
        } catch (Exception e) {
            return null;
        }
    }

    private Object getMainGuild(Object discordSRV) {
        try {
            return discordSRV.getClass().getMethod("getMainGuild").invoke(discordSRV);
        } catch (Exception e) {
            return null;
        }
    }

    private void logToDiscord(Object discordSRV, String message) {
        String channelId = plugin.getConfig().getString("discord.log-channel", "");
        if (channelId.isEmpty()) return;
        try {
            var jda = discordSRV.getClass().getMethod("getJda").invoke(discordSRV);
            if (jda == null) return;
            var channel = jda.getClass().getMethod("getTextChannelById", String.class)
                .invoke(jda, channelId);
            if (channel != null)
                channel.getClass().getMethod("sendMessage", CharSequence.class)
                    .invoke(channel, message);
        } catch (Exception ignored) {}
    }
}
