package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.modules.FollowerStore;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ModFollowService {

    public static final String FOLLOW_BUTTON_ID = "zdiscord:follow";
    public static final String UNFOLLOW_BUTTON_ID = "zdiscord:unfollow";

    private final ModRuntime runtime;
    private final FollowerStore store;
    private final Map<UUID, Long> lastNotification = new ConcurrentHashMap<>();

    public ModFollowService(ModRuntime runtime) {
        this.runtime = runtime;
        this.store = new FollowerStore(runtime.storage());
    }

    public boolean isFollowing(UUID playerId, String discordId) {
        return store.contains(playerId, discordId);
    }

    public int followerCount(UUID playerId) {
        return store.followers(playerId).size();
    }

    public Set<UUID> followedPlayers(String discordId) {
        return store.followedPlayers(discordId);
    }

    public void follow(UUID playerId, String discordId) {
        store.follow(playerId, discordId);
    }

    public void unfollow(UUID playerId, String discordId) {
        store.unfollow(playerId, discordId);
    }

    public void onPlayerJoin(UUID playerId, String playerName) {
        if (!runtime.config().getBoolean("follow.enabled", true)) return;
        runtime.runAsync(() -> notifyFollowers(playerId, playerName));
    }

    private void notifyFollowers(UUID playerId, String playerName) {
        Set<String> followers = store.followers(playerId);
        if (followers.isEmpty() || !runtime.bot().isConnected()) return;
        long cooldownMs = runtime.config().getInt("follow.join-notification-cooldown", 300) * 1000L;
        long now = System.currentTimeMillis();
        if (lastNotification.size() > 1000) {
            lastNotification.values().removeIf(t -> now - t >= cooldownMs);
        }
        Long previous = lastNotification.get(playerId);
        if (previous != null && now - previous < cooldownMs) return;
        lastNotification.put(playerId, now);
        for (String discordId : followers) {
            runtime.bot().getJda().retrieveUserById(discordId).queue(user -> {
                if (user == null || user.isBot()) return;
                EmbedBuilder embed = new EmbedBuilder()
                        .setTitle(playerName + " just logged in")
                        .setDescription("**" + playerName + "** has just joined the Minecraft server.")
                        .setColor(0x2ECC71)
                        .addField("Joined at", "<t:" + (now / 1000L) + ":F>", false)
                        .setTimestamp(Instant.ofEpochMilli(now))
                        .setFooter("You are following this player", null);
                user.openPrivateChannel().queue(
                        ch -> ch.sendMessageEmbeds(embed.build()).queue(ignored -> { }, err -> { }),
                        err -> { });
            }, err -> { });
        }
    }

    public boolean handleButton(ButtonInteractionEvent event) {
        String id = event.getComponentId();
        boolean doFollow;
        String prefix;
        if (id.startsWith(FOLLOW_BUTTON_ID + ":")) {
            doFollow = true;
            prefix = FOLLOW_BUTTON_ID + ":";
        } else if (id.startsWith(UNFOLLOW_BUTTON_ID + ":")) {
            doFollow = false;
            prefix = UNFOLLOW_BUTTON_ID + ":";
        } else {
            return false;
        }
        UUID target;
        try {
            target = UUID.fromString(id.substring(prefix.length()));
        } catch (IllegalArgumentException invalid) {
            event.reply("That player is no longer tracked.").setEphemeral(true).queue();
            return true;
        }
        String name = runtime.resolveName(target);
        String discordId = event.getUser().getId();
        if (doFollow) {
            follow(target, discordId);
            event.reply("You will now be notified when **" + name + "** joins the server.")
                    .setEphemeral(true).queue();
        } else {
            unfollow(target, discordId);
            event.reply("You will no longer be notified when **" + name + "** joins the server.")
                    .setEphemeral(true).queue();
        }
        return true;
    }

    public Button followButton(UUID target) {
        return Button.success(FOLLOW_BUTTON_ID + ":" + target, "\ud83d\udd14 Follow");
    }

    public Button unfollowButton(UUID target) {
        return Button.secondary(UNFOLLOW_BUTTON_ID + ":" + target, "\ud83d\udd15 Unfollow");
    }
}
