package dev.demonz.zdiscord.modules;

import dev.demonz.zdiscord.ZDiscord;
import dev.demonz.zdiscord.api.events.ZDiscordPlayerLinkEvent;
import dev.demonz.zdiscord.discord.BotManager;
import dev.demonz.zdiscord.platform.PlatformAdapter;
import dev.demonz.zdiscord.util.LuckPermsBridge;
import dev.demonz.zdiscord.util.ZLogger;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class RoleSyncModule {

    public enum Direction {
        DISCORD_TO_MINECRAFT,
        MINECRAFT_TO_DISCORD,
        BOTH;

        public boolean includesDiscordToMinecraft() {
            return this != MINECRAFT_TO_DISCORD;
        }

        public boolean includesMinecraftToDiscord() {
            return this != DISCORD_TO_MINECRAFT;
        }

        static Direction parse(String raw) {
            if (raw == null || raw.isBlank()) return DISCORD_TO_MINECRAFT;
            return switch (raw.trim().toLowerCase(Locale.ROOT).replace('_', '-')) {
                case "discord-to-minecraft", "discord-to-mc" -> DISCORD_TO_MINECRAFT;
                case "minecraft-to-discord", "mc-to-discord" -> MINECRAFT_TO_DISCORD;
                case "both", "two-way", "bidirectional" -> BOTH;
                default -> null;
            };
        }
    }

    public record Mapping(String discordRoleId, String luckyPermsGroup, Direction direction) {
        public Mapping {
            discordRoleId = discordRoleId == null ? "" : discordRoleId.trim();
            luckyPermsGroup = luckyPermsGroup == null ? "" : luckyPermsGroup.trim();
            direction = direction == null ? Direction.DISCORD_TO_MINECRAFT : direction;
        }
    }

    private final ZDiscord plugin;
    private final AtomicBoolean missingWarned = new AtomicBoolean();
    private volatile boolean running;
    private volatile List<Mapping> mappings = List.of();
    private volatile String linkedGroup = "";
    private volatile boolean removeOnUnlink = true;
    private volatile boolean syncOnJoin = true;
    private volatile boolean syncOnRoleChange = true;
    private volatile int syncIntervalSeconds = 300;
    private PlatformAdapter.TaskHandle timer;

    public RoleSyncModule(ZDiscord plugin) {
        this.plugin = plugin;
    }

    public synchronized void init() {
        loadSettings();
        running = true;
        restartTimer();
        warnIfMissing();
        ZLogger.info(ZLogger.Category.MODULES, "Role sync enabled ("
                + mappings.size() + " mapping" + (mappings.size() == 1 ? "" : "s")
                + (linkedGroup.isEmpty() ? "" : ", linked group " + linkedGroup)
                + ", interval " + syncIntervalSeconds + "s).");
    }

    public synchronized void reload() {
        if (!running) {
            init();
            return;
        }
        loadSettings();
        restartTimer();
        warnIfMissing();
    }

    public synchronized void shutdown() {
        running = false;
        cancelTimer();
    }

    private void loadSettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();
        mappings = parseMappings(config.getMapList("role-sync.mappings"),
                warning -> ZLogger.warn(ZLogger.Category.MODULES, warning));
        String configuredLinkedGroup = config.getString("role-sync.linked-group", "").trim();
        if (!configuredLinkedGroup.isEmpty() && !LuckPermsBridge.validGroup(configuredLinkedGroup)) {
            ZLogger.warn(ZLogger.Category.MODULES,
                    "Ignoring invalid role-sync.linked-group: " + configuredLinkedGroup);
            configuredLinkedGroup = "";
        }
        linkedGroup = configuredLinkedGroup;
        removeOnUnlink = config.getBoolean("role-sync.remove-on-unlink", true);
        syncOnJoin = config.getBoolean("role-sync.sync-on-join", true);
        syncOnRoleChange = config.getBoolean("role-sync.sync-on-role-change", true);
        syncIntervalSeconds = Math.max(0, config.getInt("role-sync.sync-interval-seconds", 300));
    }

    static List<Mapping> parseMappings(List<Map<?, ?>> entries, Consumer<String> warn) {
        if (entries == null || entries.isEmpty()) return List.of();
        List<Mapping> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map<?, ?> entry : entries) {
            if (entry == null) continue;
            String roleId = text(entry, "discord-role-id");
            if (roleId.isEmpty()) roleId = text(entry, "role-id");
            String group = text(entry, "luckperms-group");
            if (group.isEmpty()) group = text(entry, "group");
            Direction direction = Direction.parse(text(entry, "direction"));
            if (!TicketModule.isUsableSnowflake(roleId)) {
                warn.accept("Skipping role-sync mapping with invalid Discord role ID: " + roleId);
                continue;
            }
            if (!LuckPermsBridge.validGroup(group)) {
                warn.accept("Skipping role-sync mapping with invalid LuckPerms group: " + group);
                continue;
            }
            if (direction == null) {
                warn.accept("Skipping role-sync mapping with unknown direction: " + text(entry, "direction"));
                continue;
            }
            if (!seen.add(roleId + "|" + group.toLowerCase(Locale.ROOT) + "|" + direction)) continue;
            result.add(new Mapping(roleId, group, direction));
        }
        return List.copyOf(result);
    }

    private static String text(Map<?, ?> entry, String key) {
        Object value = entry.get(key);
        return value == null ? "" : value.toString().trim();
    }

    private synchronized void restartTimer() {
        cancelTimer();
        if (!running || syncIntervalSeconds <= 0) return;
        long ticks = syncIntervalSeconds * 20L;
        timer = plugin.getPlatformAdapter().scheduleAsyncTimer(this::periodicSync, ticks, ticks);
    }

    private synchronized void cancelTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    private void periodicSync() {
        if (!running) return;
        try {
            plugin.getPlatformAdapter().runSync(() -> {
                if (!running) return;
                List<UUID> online = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) online.add(player.getUniqueId());
                if (online.isEmpty()) return;
                plugin.getPlatformAdapter().runAsync(() -> {
                    for (UUID playerId : online) {
                        if (!running) return;
                        syncLinkedPlayer(playerId);
                    }
                });
            });
        } catch (RuntimeException failure) {
            ZLogger.debug(ZLogger.Category.MODULES,
                    "Role sync timer could not schedule work: " + failure.getMessage());
        }
    }

    public void onPlayerJoin(Player player) {
        if (!running || !syncOnJoin || player == null) return;
        UUID playerId = player.getUniqueId();
        plugin.getPlatformAdapter().runAsync(() -> {
            if (running) syncLinkedPlayer(playerId);
        });
    }

    public void onPlayerLink(ZDiscordPlayerLinkEvent event) {
        if (!running || event == null) return;
        if (event.isLinked()) {
            handleLinked(event.getPlayerUUID(), event.getDiscordId());
        } else {
            handleUnlinked(event.getPlayerUUID(), event.getDiscordId());
        }
    }

    private void handleLinked(UUID playerId, String discordId) {
        if (playerId == null) return;
        if (!linkedGroup.isEmpty()) applyGroup(playerId, linkedGroup, true);
        if (discordId == null || discordId.isBlank()) return;
        Guild guild = guild();
        if (guild == null) return;
        Member member = guild.getMemberById(discordId);
        if (member != null) {
            syncMember(guild, member, playerId);
        } else {
            guild.retrieveMemberById(discordId).queue(retrieved -> {
                if (running) syncMember(guild, retrieved, playerId);
            }, error -> plugin.debug("Could not retrieve linked member: " + error.getMessage()));
        }
    }

    private void handleUnlinked(UUID playerId, String discordId) {
        if (playerId == null || !removeOnUnlink) return;
        if (!linkedGroup.isEmpty()) applyGroup(playerId, linkedGroup, false);
        Set<String> groups = mappings.stream()
                .filter(mapping -> mapping.direction().includesDiscordToMinecraft())
                .map(Mapping::luckyPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String group : groups) applyGroup(playerId, group, false);
        if (discordId == null || discordId.isBlank()) return;
        Set<String> roleIds = mappings.stream()
                .filter(mapping -> mapping.direction().includesMinecraftToDiscord())
                .map(Mapping::discordRoleId)
                .collect(Collectors.toSet());
        if (roleIds.isEmpty()) return;
        Guild guild = guild();
        if (guild == null) return;
        Member member = guild.getMemberById(discordId);
        if (member == null) return;
        for (String roleId : roleIds) {
            Role role = guild.getRoleById(roleId);
            if (role != null && member.getRoles().contains(role)) {
                removeRole(guild, member, role);
            }
        }
    }

    public void onDiscordRolesChanged(Guild guild, Member member, List<Role> changedRoles, boolean added) {
        if (!running || !syncOnRoleChange || guild == null || member == null
                || changedRoles == null || changedRoles.isEmpty()) return;
        if (member.getUser().isBot()) return;
        UUID playerId = linkedPlayer(member.getId());
        if (playerId == null) return;
        Set<String> changedRoleIds = changedRoles.stream()
                .filter(Objects::nonNull)
                .map(Role::getId)
                .collect(Collectors.toSet());
        if (changedRoleIds.isEmpty()) return;
        List<Mapping> current = mappings;
        Set<String> addGroups = new LinkedHashSet<>();
        Set<String> removeGroups = new LinkedHashSet<>();
        for (Mapping mapping : current) {
            if (!mapping.direction().includesDiscordToMinecraft()) continue;
            if (!changedRoleIds.contains(mapping.discordRoleId())) continue;
            if (added) addGroups.add(mapping.luckyPermsGroup());
            else removeGroups.add(mapping.luckyPermsGroup());
        }
        for (String group : addGroups) applyGroup(playerId, group, true);
        if (removeGroups.isEmpty()) return;
        Set<String> remainingRoles = member.getRoles().stream()
                .map(Role::getId)
                .filter(id -> !changedRoleIds.contains(id))
                .collect(Collectors.toSet());
        for (String group : removeGroups) {
            boolean stillMapped = current.stream().anyMatch(mapping ->
                    mapping.direction().includesDiscordToMinecraft()
                            && mapping.luckyPermsGroup().equalsIgnoreCase(group)
                            && remainingRoles.contains(mapping.discordRoleId()));
            if (!stillMapped) applyGroup(playerId, group, false);
        }
    }

    private void syncMember(Guild guild, Member member, UUID playerId) {
        if (!running || guild == null || member == null || playerId == null) return;
        if (member.getUser().isBot()) return;
        syncDiscordToMinecraft(member, playerId);
        syncMinecraftToDiscord(guild, member, playerId);
    }

    private void syncDiscordToMinecraft(Member member, UUID playerId) {
        List<Mapping> current = mappings;
        if (current.stream().noneMatch(mapping -> mapping.direction().includesDiscordToMinecraft())) return;
        Set<String> memberRoles = member.getRoles().stream().map(Role::getId).collect(Collectors.toSet());
        Set<String> desiredGroups = current.stream()
                .filter(mapping -> mapping.direction().includesDiscordToMinecraft())
                .filter(mapping -> memberRoles.contains(mapping.discordRoleId()))
                .map(Mapping::luckyPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> allGroups = current.stream()
                .filter(mapping -> mapping.direction().includesDiscordToMinecraft())
                .map(Mapping::luckyPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String group : desiredGroups) applyGroup(playerId, group, true);
        for (String group : allGroups) {
            if (!desiredGroups.contains(group)) applyGroup(playerId, group, false);
        }
    }

    private void syncMinecraftToDiscord(Guild guild, Member member, UUID playerId) {
        List<Mapping> current = mappings;
        if (current.stream().noneMatch(mapping -> mapping.direction().includesMinecraftToDiscord())) return;
        if (!LuckPermsBridge.available()) {
            warnMissing();
            return;
        }
        Set<String> groups = LuckPermsBridge.groups(playerId);
        if (groups == null) return;
        Set<String> memberRoles = member.getRoles().stream().map(Role::getId).collect(Collectors.toSet());
        Set<String> processed = new HashSet<>();
        for (Mapping mapping : current) {
            if (!mapping.direction().includesMinecraftToDiscord()) continue;
            if (!processed.add(mapping.discordRoleId() + "|" + mapping.luckyPermsGroup().toLowerCase(Locale.ROOT))) {
                continue;
            }
            Role role = guild.getRoleById(mapping.discordRoleId());
            if (role == null) continue;
            boolean hasGroup = groups.stream().anyMatch(group -> group.equalsIgnoreCase(mapping.luckyPermsGroup()));
            boolean hasRole = memberRoles.contains(mapping.discordRoleId());
            if (hasGroup && !hasRole) {
                addRole(guild, member, role);
            } else if (!hasGroup && hasRole) {
                removeRole(guild, member, role);
            }
        }
    }

    public boolean requestSync(UUID playerId) {
        if (!running || playerId == null) return false;
        LinkModule link = plugin.getLinkModule();
        if (link == null) return false;
        String discordId = link.getDiscordId(playerId);
        if (discordId == null || discordId.isBlank()) return false;
        Guild guild = guild();
        if (guild == null) return false;
        Member member = guild.getMemberById(discordId);
        if (member != null) {
            plugin.getPlatformAdapter().runAsync(() -> {
                if (running) syncMember(guild, member, playerId);
            });
            return true;
        }
        guild.retrieveMemberById(discordId).queue(retrieved -> {
            if (!running) return;
            plugin.getPlatformAdapter().runAsync(() -> {
                if (running) syncMember(guild, retrieved, playerId);
            });
        }, error -> plugin.debug("Could not retrieve role-sync member: " + error.getMessage()));
        return true;
    }

    public int syncOnline() {
        if (!running) return 0;
        LinkModule link = plugin.getLinkModule();
        if (link == null) return 0;
        List<UUID> linked = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (link.getDiscordId(player.getUniqueId()) != null) linked.add(player.getUniqueId());
        }
        int scheduled = 0;
        for (UUID playerId : linked) {
            if (requestSync(playerId)) scheduled++;
        }
        return scheduled;
    }

    private void syncLinkedPlayer(UUID playerId) {
        if (!running || playerId == null) return;
        LinkModule link = plugin.getLinkModule();
        if (link == null) return;
        String discordId = link.getDiscordId(playerId);
        if (discordId == null || discordId.isBlank()) return;
        Guild guild = guild();
        if (guild == null) return;
        Member member = guild.getMemberById(discordId);
        if (member != null) {
            syncMember(guild, member, playerId);
            return;
        }
        guild.retrieveMemberById(discordId).queue(retrieved -> {
            if (running) syncMember(guild, retrieved, playerId);
        }, error -> plugin.debug("Could not retrieve role-sync member: " + error.getMessage()));
    }

    private UUID linkedPlayer(String discordId) {
        LinkModule link = plugin.getLinkModule();
        return link == null || discordId == null ? null : link.getPlayerUUID(discordId);
    }

    private Guild guild() {
        BotManager bot = plugin.getBotManager();
        if (bot == null || !bot.isConnected()) return null;
        return bot.getGuild();
    }

    private void applyGroup(UUID playerId, String group, boolean add) {
        String command = LuckPermsBridge.groupCommand(playerId, group, add);
        if (command == null) return;
        if (!LuckPermsBridge.available()) {
            warnMissing();
            return;
        }
        try {
            plugin.getPlatformAdapter().runSync(() -> {
                try {
                    if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                        ZLogger.debug(ZLogger.Category.MODULES,
                                "LuckPerms group command was not accepted: " + command);
                    }
                } catch (RuntimeException failure) {
                    ZLogger.warn(ZLogger.Category.MODULES,
                            "Failed to update LuckPerms group: " + failure.getMessage());
                }
            });
        } catch (RuntimeException failure) {
            ZLogger.debug(ZLogger.Category.MODULES,
                    "Could not schedule LuckPerms group update: " + failure.getMessage());
        }
    }

    private void addRole(Guild guild, Member member, Role role) {
        guild.addRoleToMember(member, role).queue(
                success -> plugin.debug("Role sync added " + role.getName() + " to " + member.getEffectiveName()),
                error -> plugin.debug("Role sync failed to add role: " + error.getMessage()));
    }

    private void removeRole(Guild guild, Member member, Role role) {
        guild.removeRoleFromMember(member, role).queue(
                success -> plugin.debug("Role sync removed " + role.getName() + " from " + member.getEffectiveName()),
                error -> plugin.debug("Role sync failed to remove role: " + error.getMessage()));
    }

    private void warnIfMissing() {
        if (running && !LuckPermsBridge.available()) warnMissing();
    }

    private void warnMissing() {
        if (missingWarned.compareAndSet(false, true)) {
            ZLogger.warn(ZLogger.Category.MODULES,
                    "Role sync requires LuckPerms to be installed; Discord roles will not change Minecraft groups.");
        }
    }

    public boolean isRunning() { return running; }
    public List<Mapping> mappings() { return mappings; }
    public int mappingCount() { return mappings.size(); }
    public String linkedGroup() { return linkedGroup; }
    public boolean isRemoveOnUnlink() { return removeOnUnlink; }
    public boolean isSyncOnJoin() { return syncOnJoin; }
    public boolean isSyncOnRoleChange() { return syncOnRoleChange; }
    public int syncIntervalSeconds() { return syncIntervalSeconds; }
    public boolean isLuckPermsAvailable() { return LuckPermsBridge.available(); }
}
