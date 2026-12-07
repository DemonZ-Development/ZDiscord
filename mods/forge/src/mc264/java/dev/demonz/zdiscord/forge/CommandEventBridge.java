package dev.demonz.zdiscord.forge;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.CommandEvent;

final class CommandEventBridge {

    private CommandEventBridge() {
    }

    static void dispatch(CommandEvent event, ZDiscordForge platform) {
        var source = event.getContext();
        if (source != null && source.getEntity() instanceof ServerPlayer player) {
            platform.commandExecuted(player.getName().getString(), event.getParseResults().commandString());
        }
    }
}
