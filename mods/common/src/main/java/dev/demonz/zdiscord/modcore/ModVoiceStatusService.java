package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModVoiceStatusService {

    private final ModRuntime runtime;
    private final Set<UUID> inVoice = ConcurrentHashMap.newKeySet();
    private volatile String voiceChannelId = "";

    public ModVoiceStatusService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void start() {
        clearAll();
        if (!runtime.config().getBoolean("voice-status.enabled", true)) {
            voiceChannelId = "";
            return;
        }
        voiceChannelId = runtime.config().getString("voice-status.channel", "").trim();
        if (voiceChannelId.isEmpty() || !runtime.bot().isConnected()) return;
        Guild guild = runtime.bot().guild();
        if (guild == null) return;
        VoiceChannel vc = guild.getVoiceChannelById(voiceChannelId);
        if (vc == null) return;
        for (Member member : vc.getMembers()) {
            markMember(member, true);
        }
    }

    public void onVoiceUpdate(GuildVoiceUpdateEvent event) {
        String id = voiceChannelId;
        if (id.isEmpty()) return;
        String joined = event.getChannelJoined() != null ? event.getChannelJoined().getId() : null;
        String left = event.getChannelLeft() != null ? event.getChannelLeft().getId() : null;
        if (id.equals(joined)) {
            markMember(event.getMember(), true);
        } else if (id.equals(left)) {
            markMember(event.getMember(), false);
        }
    }

    public void refreshPlayer(UUID playerId, String playerName) {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null || playerId == null) return;
        if (inVoice.contains(playerId)) {
            adapter.setPlayerListName(playerId, playerName + " \u00a7b(V)");
        } else {
            adapter.clearPlayerListName(playerId);
        }
    }

    public boolean isInVoice(UUID playerId) {
        return playerId != null && inVoice.contains(playerId);
    }

    public String tabListSuffix(UUID playerId) {
        return isInVoice(playerId) ? " \u00a7b(V)" : "";
    }

    private void markMember(Member member, boolean joined) {
        if (member == null) return;
        UUID playerId = runtime.links().player(member.getId());
        if (playerId == null) return;
        if (joined) inVoice.add(playerId);
        else inVoice.remove(playerId);
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        adapter.playerName(playerId).ifPresent(name -> refreshPlayer(playerId, name));
    }

    private void clearAll() {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) {
            for (UUID uuid : inVoice) {
                adapter.clearPlayerListName(uuid);
            }
        }
        inVoice.clear();
    }

    public void reload() {
        start();
    }

    public void shutdown() {
        clearAll();
    }
}
