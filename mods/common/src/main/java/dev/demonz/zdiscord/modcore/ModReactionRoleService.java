package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.message.react.GenericMessageReactionEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class ModReactionRoleService {

    private static final Pattern PERMISSION_PATTERN = Pattern.compile("^[a-z0-9._-]+$");

    record RoleMapping(String roleId, String permission) {
    }

    private final ModRuntime runtime;
    private final Map<String, Map<String, RoleMapping>> stored = new ConcurrentHashMap<>();
    private volatile Map<String, Map<String, RoleMapping>> mappings = Map.of();
    private volatile boolean enabled;

    public ModReactionRoleService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void reload() {
        enabled = runtime.config().getBoolean("reaction-roles.enabled", true);
        stored.clear();
        Map<String, Object> root = runtime.storage().loadRootMap("reaction_roles.yml");
        if (root.get("messages") instanceof Map<?, ?> msgs) {
            for (Map.Entry<?, ?> entry : msgs.entrySet()) {
                String messageId = String.valueOf(entry.getKey());
                if (!(entry.getValue() instanceof Map<?, ?> emojiSection)) continue;
                Map<String, RoleMapping> emojiMap = new ConcurrentHashMap<>();
                for (Map.Entry<?, ?> sub : emojiSection.entrySet()) {
                    if (!(sub.getValue() instanceof Map<?, ?> details)) continue;
                    String emoji = String.valueOf(sub.getKey());
                    String roleId = string(details, "role-id");
                    String perm = string(details, "permission");
                    if (!perm.isEmpty() && !PERMISSION_PATTERN.matcher(perm).matches()) continue;
                    emojiMap.put(emoji, new RoleMapping(roleId, perm));
                }
                stored.put(messageId, emojiMap);
            }
        }
        refreshCombined();
    }

    private void refreshCombined() {
        Map<String, Map<String, RoleMapping>> combined = new HashMap<>();
        stored.forEach((msg, entries) -> combined.put(msg, new HashMap<>(entries)));
        for (Map<String, Object> entry : runtime.config().getMapList("reaction-roles.mappings")) {
            String message = string(entry, "message-id");
            String role = string(entry, "role-id");
            String emoji = string(entry, "emoji");
            String perm = string(entry, "minecraft-permission");
            if (perm.isEmpty()) perm = string(entry, "permission");
            if (!ModColorUtil.isUsableSnowflake(message) || !ModColorUtil.isUsableSnowflake(role)
                    || emoji.isBlank() || (!perm.isEmpty() && !PERMISSION_PATTERN.matcher(perm).matches())) {
                runtime.logger().warning("Skipping invalid reaction-roles.mappings entry for message " + message);
                continue;
            }
            try {
                emoji = Emoji.fromFormatted(emoji).getAsReactionCode();
            } catch (IllegalArgumentException invalid) {
                runtime.logger().warning("Skipping invalid reaction-role emoji for message " + message);
                continue;
            }
            combined.computeIfAbsent(message, ignored -> new HashMap<>()).put(emoji, new RoleMapping(role, perm));
        }
        combined.replaceAll((msg, entries) -> Map.copyOf(entries));
        mappings = Map.copyOf(combined);
    }

    public void handleReaction(GenericMessageReactionEvent event, boolean add) {
        if (!enabled || !event.isFromGuild()) return;
        String guildId = runtime.config().getString("bot.guild-id", "").trim();
        if (!guildId.equals(event.getGuild().getId())) return;
        String emoji = event.getEmoji().getAsReactionCode();
        Map<String, RoleMapping> forMsg = mappings.get(event.getMessageId());
        if (forMsg == null) return;
        RoleMapping mapping = forMsg.get(emoji);
        if (mapping == null) return;
        Runnable apply = () -> {
            Member member = event.getMember();
            if (member == null || member.getUser().isBot()) return;
            applyRole(event.getGuild(), member, mapping.roleId(), add);
            applyPermission(event.getUserId(), mapping.permission(), add);
        };
        if (event.getMember() != null) {
            apply.run();
        } else {
            event.retrieveMember().queue(member -> {
                if (member.getUser().isBot()) return;
                applyRole(event.getGuild(), member, mapping.roleId(), add);
                applyPermission(event.getUserId(), mapping.permission(), add);
            }, err -> { });
        }
    }

    private void applyRole(Guild guild, Member member, String roleId, boolean add) {
        if (roleId == null || roleId.isEmpty()) return;
        Role role = guild.getRoleById(roleId);
        if (role == null) return;
        if (add) guild.addRoleToMember(member, role).queue(ignored -> { }, err -> { });
        else guild.removeRoleFromMember(member, role).queue(ignored -> { }, err -> { });
    }

    private void applyPermission(String discordId, String permission, boolean grant) {
        if (permission == null || permission.isEmpty()) return;
        UUID playerId = runtime.links().player(discordId);
        if (playerId == null) return;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        String cmd = "lp user " + playerId + " permission " + (grant ? "set " : "unset ")
                + permission + (grant ? " true" : "");
        adapter.dispatchConsole(cmd);
    }

    private static String string(Map<?, ?> entry, String key) {
        Object value = entry.get(key);
        return value == null ? "" : value.toString().trim();
    }

    public int mappingCount() {
        int total = 0;
        for (Map<String, RoleMapping> inner : mappings.values()) total += inner.size();
        return total;
    }

    public Map<String, Map<String, Object>> dumpStored() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        stored.forEach((k, v) -> {
            Map<String, Object> inner = new LinkedHashMap<>();
            v.forEach((emoji, m) -> inner.put(emoji, Map.of("role-id", m.roleId(), "permission", m.permission())));
            out.put(k, inner);
        });
        return out;
    }
}
