package dev.demonz.zdiscord.modshared;

import dev.demonz.zdiscord.modcore.ModServerAdapter;
import dev.demonz.zdiscord.util.ModLoaderRuntime;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModServerBridge implements ModServerAdapter {

    private final String loaderName;
    private final String minecraftVersion;
    private final Map<UUID, String> tabListOverrides = new ConcurrentHashMap<>();
    private final Deque<Double> tpsSamples = new ArrayDeque<>();
    private volatile MinecraftServer server;
    private volatile ModLoaderRuntime loaderRuntime = ModLoaderRuntime.empty();
    private long lastSampleMs;

    public ModServerBridge(String loaderName, String minecraftVersion) {
        this.loaderName = loaderName;
        this.minecraftVersion = minecraftVersion;
    }

    public void setServer(MinecraftServer server) {
        this.server = server;
        this.loaderRuntime = ModLoaderRuntime.detect(Set.of(loaderName), name -> {
            try {
                Class.forName(name);
                return true;
            } catch (ClassNotFoundException ignored) {
                return false;
            }
        });
    }

    public void clear() {
        this.server = null;
        this.tabListOverrides.clear();
    }

    public MinecraftServer server() {
        return server;
    }

    public void recordTick() {
        long now = System.currentTimeMillis();
        if (now - lastSampleMs < 1000L) return;
        lastSampleMs = now;
        double current = tps();
        synchronized (tpsSamples) {
            tpsSamples.addLast(current);
            while (tpsSamples.size() > 900) tpsSamples.pollFirst();
        }
    }

    public String tabListOverride(UUID id) {
        return id == null ? null : tabListOverrides.get(id);
    }

    @Override
    public String loaderName() {
        return loaderName;
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public int onlineCount() {
        MinecraftServer current = server;
        return current == null ? 0 : current.getPlayerCount();
    }

    @Override
    public int maxPlayers() {
        MinecraftServer current = server;
        return current == null ? 0 : current.getPlayerList().getMaxPlayers();
    }

    @Override
    public List<OnlinePlayer> onlinePlayers() {
        MinecraftServer current = server;
        if (current == null) return List.of();
        return current.getPlayerList().getPlayers().stream()
                .map(player -> new OnlinePlayer(player.getUUID(), player.getName().getString()))
                .toList();
    }

    @Override
    public Optional<String> playerName(UUID id) {
        if (id == null) return Optional.empty();
        return onlinePlayers().stream()
                .filter(player -> player.id().equals(id))
                .map(OnlinePlayer::name)
                .findFirst();
    }

    @Override
    public Optional<String> offlinePlayerName(UUID id) {
        Optional<String> online = playerName(id);
        if (online.isPresent()) return online;
        MinecraftServer current = server;
        if (current == null || id == null) return Optional.empty();
        try {
            return current.services().nameToIdCache().get(id).map(NameAndId::name);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<UUID> offlinePlayerId(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        Optional<UUID> online = onlinePlayers().stream()
                .filter(player -> player.name().equalsIgnoreCase(name))
                .map(OnlinePlayer::id)
                .findFirst();
        if (online.isPresent()) return online;
        MinecraftServer current = server;
        if (current == null) return Optional.empty();
        try {
            return current.services().nameToIdCache().get(name).map(NameAndId::id);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
    }

    @Override
    public void broadcastChat(String legacyMessage) {
        MinecraftServer current = server;
        if (current == null) return;
        current.execute(() -> current.getPlayerList()
                .broadcastSystemMessage(TextUtil.parseLegacy(legacyMessage), false));
    }

    @Override
    public void broadcastClickable(String legacyMessage, List<ClickableLink> links) {
        MinecraftServer current = server;
        if (current == null) return;
        Component component = TextUtil.parseClickable(legacyMessage, links);
        current.execute(() -> current.getPlayerList().broadcastSystemMessage(component, false));
    }

    @Override
    public void sendToPlayer(UUID id, String legacyMessage) {
        MinecraftServer current = server;
        if (current == null || id == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player != null) player.sendSystemMessage(TextUtil.parseLegacy(legacyMessage));
        });
    }

    @Override
    public void sendClickableToPlayer(UUID id, String legacyMessage, List<ClickableLink> links) {
        MinecraftServer current = server;
        if (current == null || id == null) return;
        Component component = TextUtil.parseClickable(legacyMessage, links);
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player != null) player.sendSystemMessage(component);
        });
    }

    @Override
    public void sendConsoleMessage(String message) {
        MinecraftServer current = server;
        if (current == null || message == null) return;
        current.execute(() -> current.sendSystemMessage(Component.literal(message)));
    }

    @Override
    public void kickPlayer(UUID id, String legacyMessage) {
        MinecraftServer current = server;
        if (current == null || id == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player != null && player.connection != null) {
                player.connection.disconnect(TextUtil.parseLegacy(legacyMessage));
            }
        });
    }

    @Override
    public boolean isAdmin(UUID id) {
        MinecraftServer current = server;
        if (current == null || id == null) return false;
        ServerPlayer player = findPlayer(current, id);
        return player != null && current.getPlayerList().isOp(player.nameAndId());
    }

    @Override
    public boolean hasPermission(UUID id, String node) {
        Boolean lpResult = checkLuckPermsPermission(id, node);
        if (lpResult != null) return lpResult;
        return ModServerAdapter.super.hasPermission(id, node);
    }

    @Override
    public void sendTitle(UUID id, String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        MinecraftServer current = server;
        if (current == null || id == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player == null || player.connection == null) return;
            player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeInTicks, stayTicks, fadeOutTicks));
            player.connection.send(new ClientboundSetTitleTextPacket(TextUtil.parseLegacy(title == null ? "" : title)));
            player.connection.send(new ClientboundSetSubtitleTextPacket(TextUtil.parseLegacy(subtitle == null ? "" : subtitle)));
        });
    }

    @Override
    public void playSound(UUID id, String soundId, float volume, float pitch) {
        MinecraftServer current = server;
        if (current == null || id == null || soundId == null || soundId.isBlank()) return;
        Identifier identifier = normalizeIdentifier(soundId);
        if (identifier == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player == null || player.connection == null) return;
            BuiltInRegistries.SOUND_EVENT.get(identifier).ifPresent(holder -> {
                Holder<SoundEvent> sound = holder;
                player.connection.send(new ClientboundSoundPacket(sound, SoundSource.AMBIENT,
                        player.getX(), player.getY(), player.getZ(), volume, pitch,
                        player.level().getRandom().nextLong()));
            });
        });
    }

    @Override
    public void spawnParticles(UUID id, String particleId, int count) {
        MinecraftServer current = server;
        if (current == null || id == null || particleId == null || particleId.isBlank()) return;
        Identifier identifier = normalizeIdentifier(particleId);
        if (identifier == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player == null) return;
            ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getValue(identifier);
            if (type instanceof ParticleOptions options) {
                player.level().sendParticles(player, options, false, false,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        Math.max(1, count), 0.5, 0.5, 0.5, 0.02);
            }
        });
    }

    @Override
    public void setPlayerListName(UUID id, String legacyName) {
        if (id == null || legacyName == null) return;
        tabListOverrides.put(id, legacyName);
        sendTabUpdate(id);
    }

    @Override
    public void clearPlayerListName(UUID id) {
        if (id == null) return;
        if (tabListOverrides.remove(id) != null) sendTabUpdate(id);
    }

    private void sendTabUpdate(UUID id) {
        MinecraftServer current = server;
        if (current == null) return;
        current.execute(() -> {
            ServerPlayer player = findPlayer(current, id);
            if (player == null) return;
            current.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, player));
        });
    }

    @Override
    public String playerWorldName(UUID id) {
        MinecraftServer current = server;
        if (current == null || id == null) return "world";
        ServerPlayer player = findPlayer(current, id);
        return player == null ? "world" : player.level().dimension().identifier().toString();
    }

    @Override
    public String playerGameMode(UUID id) {
        MinecraftServer current = server;
        if (current == null || id == null) return "SURVIVAL";
        ServerPlayer player = findPlayer(current, id);
        return player == null ? "SURVIVAL" : player.gameMode().getName().toUpperCase(Locale.ROOT);
    }

    @Override
    public void dispatchConsole(String command) {
        MinecraftServer current = server;
        if (current == null || command == null || command.isBlank()) return;
        current.execute(() -> current.getCommands()
                .performPrefixedCommand(current.createCommandSourceStack(), command));
    }

    @Override
    public double tps() {
        MinecraftServer current = server;
        if (current == null) return 20.0;
        long nanos = current.getAverageTickTimeNanos();
        return nanos <= 0 ? 20.0 : Math.min(20.0, 1_000_000_000.0 / nanos);
    }

    @Override
    public double[] tpsHistory() {
        double current = tps();
        synchronized (tpsSamples) {
            if (tpsSamples.isEmpty()) return new double[]{current, current, current};
            double[] arr = tpsSamples.stream().mapToDouble(Double::doubleValue).toArray();
            return new double[]{
                    averageTail(arr, 60),
                    averageTail(arr, 300),
                    averageTail(arr, 900)
            };
        }
    }

    private static double averageTail(double[] arr, int count) {
        int start = Math.max(0, arr.length - count);
        double sum = 0.0;
        for (int i = start; i < arr.length; i++) sum += arr[i];
        return sum / Math.max(1, arr.length - start);
    }

    @Override
    public void executeOnServer(Runnable task) {
        MinecraftServer current = server;
        if (current == null) {
            task.run();
            return;
        }
        current.execute(task);
    }

    @Override
    public ModLoaderRuntime loaderRuntime() {
        return loaderRuntime;
    }

    private static ServerPlayer findPlayer(MinecraftServer server, UUID id) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getUUID().equals(id)) return player;
        }
        return null;
    }

    private static Identifier normalizeIdentifier(String raw) {
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        if (!clean.contains(":")) clean = clean.replace('_', '.');
        return Identifier.tryParse(clean);
    }

    private static Boolean checkLuckPermsPermission(UUID id, String node) {
        if (id == null || node == null || node.isBlank()) return null;
        try {
            Class<?> provider = Class.forName("net.luckperms.api.LuckPermsProvider");
            Object lp = provider.getMethod("get").invoke(null);
            Object userManager = lp.getClass().getMethod("getUserManager").invoke(lp);
            Object user = userManager.getClass().getMethod("getUser", UUID.class).invoke(userManager, id);
            if (user == null) return null;
            Object cached = user.getClass().getMethod("getCachedData").invoke(user);
            Object permData = cached.getClass().getMethod("getPermissionData").invoke(cached);
            Object result = permData.getClass().getMethod("checkPermission", String.class).invoke(permData, node);
            Object bool = result.getClass().getMethod("asBoolean").invoke(result);
            return bool instanceof Boolean b ? b : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
