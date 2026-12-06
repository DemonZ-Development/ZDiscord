package dev.demonz.zdiscord.neoforge;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.CommandEvent;

final class CommandEventBridge {

    private CommandEventBridge() {
    }

    static void dispatch(CommandEvent event, ZDiscordNeoForge platform) {
        var source = event.getExecutionContext();
        if (source != null && source.getEntity() instanceof ServerPlayer player) {
            platform.commandExecuted(player.getName().getString(), event.getParseResults().commandString());
        }
    }
}
