package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.util.ModLoaderRuntime;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModServerAdapter {

    record OnlinePlayer(UUID id, String name) {
    }

    record ClickableLink(String label, String url, String runCommand) {
        public static ClickableLink openUrl(String label, String url) {
            return new ClickableLink(label, url, null);
        }

        public static ClickableLink command(String label, String runCommand) {
            return new ClickableLink(label, null, runCommand);
        }
    }

    String loaderName();

    String minecraftVersion();

    int onlineCount();

    int maxPlayers();

    List<OnlinePlayer> onlinePlayers();

    Optional<String> playerName(UUID id);

    void broadcastChat(String legacyMessage);

    void sendToPlayer(UUID id, String legacyMessage);

    boolean isAdmin(UUID id);

    void dispatchConsole(String command);

    double tps();

    void executeOnServer(Runnable task);

    default double[] tpsHistory() {
        double current = tps();
        return new double[]{current, current, current};
    }

    default void broadcastClickable(String legacyMessage, List<ClickableLink> links) {
        broadcastChat(legacyMessage);
    }

    default void sendClickableToPlayer(UUID id, String legacyMessage, List<ClickableLink> links) {
        sendToPlayer(id, legacyMessage);
    }

    default void sendConsoleMessage(String message) {
    }

    default void kickPlayer(UUID id, String legacyMessage) {
    }

    default boolean hasPermission(UUID id, String node) {
        if (node == null || node.isBlank()) return isAdmin(id);
        return switch (node) {
            case "zdiscord.discord", "zdiscord.link", "zdiscord.chat", "zdiscord.ticket",
                 "zdiscord.halloween", "zdiscord.winter", "zdiscord.festivals", "zdiscord.confess" -> true;
            default -> isAdmin(id);
        };
    }

    default void sendTitle(UUID id, String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
    }

    default void playSound(UUID id, String soundId, float volume, float pitch) {
    }

    default void spawnParticles(UUID id, String particleId, int count) {
    }

    default void setPlayerListName(UUID id, String legacyName) {
    }

    default void clearPlayerListName(UUID id) {
    }

    default String playerWorldName(UUID id) {
        return "world";
    }

    default String playerGameMode(UUID id) {
        return "SURVIVAL";
    }

    default Optional<String> offlinePlayerName(UUID id) {
        return playerName(id);
    }

    default Optional<UUID> offlinePlayerId(String name) {
        if (name == null) return Optional.empty();
        return onlinePlayers().stream()
                .filter(player -> player.name().equalsIgnoreCase(name))
                .map(OnlinePlayer::id)
                .findFirst();
    }

    default ModLoaderRuntime loaderRuntime() {
        return ModLoaderRuntime.empty();
    }
}
