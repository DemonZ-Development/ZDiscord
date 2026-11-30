package dev.demonz.zdiscord.modshared;

import com.mojang.brigadier.CommandDispatcher;
import dev.demonz.zdiscord.modcore.ModRuntime;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

import java.util.UUID;
import java.util.logging.Logger;

public abstract class ModServerPlatform {

    public static final String SPAWNER_TAG = "zdiscord_spawner";
    private static volatile ModServerPlatform activeInstance;

    protected final Logger logger;
    private final String loaderName;
    private final String minecraftVersion;
    private final String version;
    private final ModServerBridge bridge;
    private final ModRuntime runtime;

    protected ModServerPlatform(String loaderName, String minecraftVersion,
                                String version, java.nio.file.Path configRoot) {
        this.loaderName = loaderName;
        this.minecraftVersion = minecraftVersion;
        this.version = version;
        this.logger = Logger.getLogger("ZDiscord/" + loaderName);
        this.bridge = new ModServerBridge(loaderName, minecraftVersion);
        this.runtime = new ModRuntime(logger, loaderName, minecraftVersion, version, configRoot);
        activeInstance = this;
    }

    public static ModServerPlatform active() {
        return activeInstance;
    }

    protected final void started(MinecraftServer server) {
        bridge.setServer(server);
        runtime.start(bridge);
    }

    protected final void stopping() {
        runtime.stop();
        bridge.clear();
    }

    protected final void ticked() {
        bridge.recordTick();
    }

    protected final void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        new ModCommands(runtime).register(dispatcher);
        logger.info("ZDiscord commands registered.");
    }

    public final Component preLoginCheck(UUID playerId, String playerName, boolean isOp) {
        String reason = runtime.checkPreLogin(playerId, playerName, isOp);
        return reason == null ? null : TextUtil.parseLegacy(reason);
    }

    protected final boolean chatCancelled(ServerPlayer player, String message) {
        return player != null && runtime.onChat(player.getUUID(), player.getName().getString(), message);
    }

    protected final void joined(ServerPlayer player) {
        if (player != null) {
            runtime.onJoin(player.getUUID(), player.getName().getString());
        }
    }

    protected final void left(ServerPlayer player) {
        if (player != null) {
            runtime.onQuit(player.getUUID(), player.getName().getString());
        }
    }

    protected final void entityKilled(LivingEntity victim, DamageSource source) {
        if (victim == null) return;
        if (victim instanceof ServerPlayer player) {
            UUID killerId = victim.getKillCredit() instanceof ServerPlayer kp ? kp.getUUID() : null;
            String message = source == null ? player.getName().getString() + " died"
                    : source.getLocalizedDeathMessage(victim).getString();
            runtime.onDeath(player.getUUID(), player.getName().getString(), killerId, message);
            return;
        }
        if (victim.getKillCredit() instanceof ServerPlayer killer) {
            String entityId = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
            boolean hostile = victim instanceof Enemy;
            String gameMode = killer.gameMode().getName().toUpperCase(java.util.Locale.ROOT);
            String world = killer.level().dimension().identifier().toString();
            boolean fromSpawner = victim.entityTags().contains(SPAWNER_TAG);
            runtime.onMobKill(killer.getUUID(), killer.getName().getString(),
                    entityId, hostile, gameMode, world, fromSpawner);
        }
    }

    public final void advancement(ServerPlayer player, String title, String advancementId) {
        if (player != null) {
            runtime.onAdvancement(player.getUUID(), player.getName().getString(), title, advancementId);
        }
    }

    public final void commandExecuted(String senderName, String rawCommand) {
        runtime.onCommand(senderName, rawCommand);
    }

    public final Component tabListName(ServerPlayer player) {
        if (player == null) return null;
        String override = bridge.tabListOverride(player.getUUID());
        return override == null ? null : TextUtil.parseLegacy(override);
    }

    public final ModRuntime runtime() {
        return runtime;
    }

    public final ModServerBridge bridge() {
        return bridge;
    }
}
