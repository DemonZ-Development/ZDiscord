package dev.demonz.zdiscord.discord.listeners;

import dev.demonz.zdiscord.ZDiscord;
import dev.demonz.zdiscord.modules.RoleSyncModule;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleAddEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleRemoveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class DiscordRoleSyncListener extends ListenerAdapter {

    private final ZDiscord plugin;

    public DiscordRoleSyncListener(ZDiscord plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onGuildMemberRoleAdd(GuildMemberRoleAddEvent event) {
        RoleSyncModule module = plugin.getRoleSyncModule();
        if (module == null || !matchesGuild(event.getGuild().getId())) return;
        module.onDiscordRolesChanged(event.getGuild(), event.getMember(), event.getRoles(), true);
    }

    @Override
    public void onGuildMemberRoleRemove(GuildMemberRoleRemoveEvent event) {
        RoleSyncModule module = plugin.getRoleSyncModule();
        if (module == null || !matchesGuild(event.getGuild().getId())) return;
        module.onDiscordRolesChanged(event.getGuild(), event.getMember(), event.getRoles(), false);
    }

    private boolean matchesGuild(String guildId) {
        String configured = plugin.getConfigManager().getString("bot.guild-id", "");
        return configured != null && !configured.isBlank() && configured.trim().equals(guildId);
    }
}
