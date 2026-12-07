package dev.demonz.zdiscord.forge;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.CommandEvent;

final class CommandEventBridge {

    private CommandEventBridge() {
    }

    static void dispatch(CommandEvent event, ZDiscordForge platform) {
        var parse = event.getParseResults();
        if (parse == null) return;
        var source = parse.getContext().getSource();
        if (source != null && source.getEntity() instanceof ServerPlayer player) {
            platform.commandExecuted(player.getName().getString(), parse.getReader().getString());
        }
    }
}
