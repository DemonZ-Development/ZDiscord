package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.util.LuckPermsBridge;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;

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
import java.util.stream.Collectors;

public final class RoleSyncService {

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

    public record Mapping(String discordRoleId, String luckPermsGroup, Direction direction) {
        public Mapping {
            discordRoleId = discordRoleId == null ? "" : discordRoleId.trim();
            luckPermsGroup = luckPermsGroup == null ? "" : luckPermsGroup.trim();
            direction = direction == null ? Direction.DISCORD_TO_MINECRAFT : direction;
        }
    }

    private static final java.util.regex.Pattern SNOWFLAKE = java.util.regex.Pattern.compile("\\d{17,20}");

    private final ModRuntime runtime;
    private final AtomicBoolean missingWarned = new AtomicBoolean();
    private volatile boolean enabled;
    private volatile List<Mapping> mappings = List.of();
    private volatile String linkedGroup = "";
    private volatile boolean removeOnUnlink = true;
    private volatile int syncIntervalSeconds = 300;

    public RoleSyncService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void loadSettings() {
        ModConfig config = runtime.config();
        mappings = parseMappings(config.getMapList("role-sync.mappings"),
                warning -> runtime.logger().warning(warning));
        String configured = config.getString("role-sync.linked-group", "").trim();
        if (!configured.isEmpty() && !LuckPermsBridge.validGroup(configured)) {
            runtime.logger().warning("Ignoring invalid role-sync.linked-group: " + configured);
            configured = "";
        }
        linkedGroup = configured;
        removeOnUnlink = config.getBoolean("role-sync.remove-on-unlink", true);
        syncIntervalSeconds = Math.max(0, config.getInt("role-sync.sync-interval-seconds", 300));
        enabled = config.getBoolean("role-sync.enabled", true);
        if (enabled && !LuckPermsBridge.available()) {
            warnMissing();
        }
    }

    static List<Mapping> parseMappings(List<Map<String, Object>> entries,
                                       java.util.function.Consumer<String> warn) {
        if (entries == null || entries.isEmpty()) return List.of();
        List<Mapping> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map<String, Object> entry : entries) {
            if (entry == null) continue;
            String roleId = text(entry, "discord-role-id");
            if (roleId.isEmpty()) roleId = text(entry, "role-id");
            String group = text(entry, "luckperms-group");
            if (group.isEmpty()) group = text(entry, "group");
            Direction direction = Direction.parse(text(entry, "direction"));
            if (!SNOWFLAKE.matcher(roleId).matches()) {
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

    private static String text(Map<String, Object> entry, String key) {
        Object value = entry.get(key);
        return value == null ? "" : value.toString().trim();
    }

    public boolean isEnabled() {
        return enabled && runtime.isRunning();
    }

    public void onLinked(UUID playerId, String discordId) {
        if (!isEnabled() || playerId == null) return;
        if (!linkedGroup.isEmpty()) applyGroup(playerId, linkedGroup, true);
        syncPlayer(playerId);
    }

    public void onUnlinked(UUID playerId, String discordId) {
        if (!isEnabled() || playerId == null || !removeOnUnlink) return;
        if (!linkedGroup.isEmpty()) applyGroup(playerId, linkedGroup, false);
        Set<String> groups = mappings.stream()
                .filter(mapping -> mapping.direction().includesDiscordToMinecraft())
                .map(Mapping::luckPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String group : groups) applyGroup(playerId, group, false);
        if (discordId == null || discordId.isBlank()) return;
        Guild guild = runtime.bot().guild();
        if (guild == null) return;
        runtime.bot().retrieveMember(discordId, member -> {
            Set<String> roleIds = mappings.stream()
                    .filter(mapping -> mapping.direction().includesMinecraftToDiscord())
                    .map(Mapping::discordRoleId)
                    .collect(Collectors.toSet());
            for (String roleId : roleIds) {
                Role role = guild.getRoleById(roleId);
                if (role != null && member.getRoles().contains(role)) {
                    guild.removeRoleFromMember(member, role).queue(
                            ignored -> { },
                            error -> runtime.logger().warning("Role sync failed to remove role: "
                                    + error.getMessage()));
                }
            }
        }, error -> runtime.logger().warning("Could not retrieve member for unlink cleanup: "
                + error.getMessage()));
    }

    public void onDiscordRolesChanged(Guild guild, Member member, List<Role> changedRoles, boolean added) {
        if (!isEnabled() || guild == null || member == null || changedRoles == null
                || changedRoles.isEmpty()) return;
        if (!runtime.config().getBoolean("role-sync.sync-on-role-change", true)) return;
        if (member.getUser().isBot()) return;
        UUID playerId = runtime.links().player(member.getId());
        if (playerId == null) return;
        Set<String> changedIds = changedRoles.stream()
                .filter(Objects::nonNull)
                .map(Role::getId)
                .collect(Collectors.toSet());
        if (changedIds.isEmpty()) return;
        List<Mapping> current = mappings;
        Set<String> addGroups = new LinkedHashSet<>();
        Set<String> removeGroups = new LinkedHashSet<>();
        for (Mapping mapping : current) {
            if (!mapping.direction().includesDiscordToMinecraft()) continue;
            if (!changedIds.contains(mapping.discordRoleId())) continue;
            if (added) addGroups.add(mapping.luckPermsGroup());
            else removeGroups.add(mapping.luckPermsGroup());
        }
        for (String group : addGroups) applyGroup(playerId, group, true);
        if (removeGroups.isEmpty()) return;
        Set<String> remaining = member.getRoles().stream()
                .map(Role::getId)
                .filter(id -> !changedIds.contains(id))
                .collect(Collectors.toSet());
        for (String group : removeGroups) {
            boolean stillMapped = current.stream().anyMatch(mapping ->
                    mapping.direction().includesDiscordToMinecraft()
                            && mapping.luckPermsGroup().equalsIgnoreCase(group)
                            && remaining.contains(mapping.discordRoleId()));
            if (!stillMapped) applyGroup(playerId, group, false);
        }
    }

    public boolean syncPlayer(UUID playerId) {
        if (!isEnabled() || playerId == null) return false;
        String discordId = runtime.links().discord(playerId);
        if (discordId == null || discordId.isBlank()) return false;
        Guild guild = runtime.bot().guild();
        if (guild == null) return false;
        runtime.bot().retrieveMember(discordId, member -> syncMember(guild, member, playerId),
                error -> runtime.logger().warning("Could not retrieve member for role sync: "
                        + error.getMessage()));
        return true;
    }

    public int syncOnline() {
        if (!isEnabled()) return 0;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return 0;
        int scheduled = 0;
        for (ModServerAdapter.OnlinePlayer player : adapter.onlinePlayers()) {
            if (syncPlayer(player.id())) scheduled++;
        }
        return scheduled;
    }

    private void syncMember(Guild guild, Member member, UUID playerId) {
        if (!isEnabled() || guild == null || member == null || playerId == null) return;
        if (member.getUser().isBot()) return;
        syncDiscordToMinecraft(member, playerId);
        syncMinecraftToDiscord(guild, member, playerId);
    }

    private void syncDiscordToMinecraft(Member member, UUID playerId) {
        List<Mapping> current = mappings;
        if (current.stream().noneMatch(m -> m.direction().includesDiscordToMinecraft())) return;
        Set<String> memberRoles = member.getRoles().stream().map(Role::getId).collect(Collectors.toSet());
        Set<String> desired = current.stream()
                .filter(m -> m.direction().includesDiscordToMinecraft())
                .filter(m -> memberRoles.contains(m.discordRoleId()))
                .map(Mapping::luckPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> all = current.stream()
                .filter(m -> m.direction().includesDiscordToMinecraft())
                .map(Mapping::luckPermsGroup)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String group : desired) applyGroup(playerId, group, true);
        for (String group : all) {
            if (!desired.contains(group)) applyGroup(playerId, group, false);
        }
    }

    private void syncMinecraftToDiscord(Guild guild, Member member, UUID playerId) {
        List<Mapping> current = mappings;
        if (current.stream().noneMatch(m -> m.direction().includesMinecraftToDiscord())) return;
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
            if (!processed.add(mapping.discordRoleId() + "|"
                    + mapping.luckPermsGroup().toLowerCase(Locale.ROOT))) continue;
            Role role = guild.getRoleById(mapping.discordRoleId());
            if (role == null) continue;
            boolean hasGroup = groups.stream().anyMatch(g -> g.equalsIgnoreCase(mapping.luckPermsGroup()));
            boolean hasRole = memberRoles.contains(mapping.discordRoleId());
            if (hasGroup && !hasRole) {
                guild.addRoleToMember(member, role).queue(ignored -> { },
                        error -> runtime.logger().warning("Role sync failed to add role: "
                                + error.getMessage()));
            } else if (!hasGroup && hasRole) {
                guild.removeRoleFromMember(member, role).queue(ignored -> { },
                        error -> runtime.logger().warning("Role sync failed to remove role: "
                                + error.getMessage()));
            }
        }
    }

    private void applyGroup(UUID playerId, String group, boolean add) {
        String command = LuckPermsBridge.groupCommand(playerId, group, add);
        if (command == null) return;
        if (!LuckPermsBridge.available()) {
            warnMissing();
            return;
        }
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        adapter.dispatchConsole(command);
    }

    private void warnMissing() {
        if (missingWarned.compareAndSet(false, true)) {
            runtime.logger().warning("Role sync requires LuckPerms to be installed; "
                    + "Discord roles will not change Minecraft groups.");
        }
    }

    public List<Mapping> mappings() {
        return mappings;
    }

    public int mappingCount() {
        return mappings.size();
    }

    public String linkedGroup() {
        return linkedGroup;
    }

    public int syncIntervalSeconds() {
        return syncIntervalSeconds;
    }

    public boolean isLuckPermsAvailable() {
        return LuckPermsBridge.available();
    }
}
