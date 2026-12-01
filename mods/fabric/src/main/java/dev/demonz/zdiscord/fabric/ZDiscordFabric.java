package dev.demonz.zdiscord.fabric;

import dev.demonz.zdiscord.modshared.ModServerPlatform;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class ZDiscordFabric extends ModServerPlatform implements DedicatedServerModInitializer {

    public ZDiscordFabric() {
        super("Fabric",
                FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
                        .getMetadata().getVersion().getFriendlyString(),
                FabricLoader.getInstance().getModContainer("zdiscord").orElseThrow()
                        .getMetadata().getVersion().getFriendlyString(),
                FabricLoader.getInstance().getConfigDir());
    }

    @Override
    public void onInitializeServer() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(this::started);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopping());
        ServerTickEvents.END_SERVER_TICK.register(server -> ticked());
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) ->
                !chatCancelled(sender, message.decoratedContent().getString()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> joined(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> left(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register(this::entityKilled);
        logger.info("ZDiscord Fabric mod initialized.");
    }
}
