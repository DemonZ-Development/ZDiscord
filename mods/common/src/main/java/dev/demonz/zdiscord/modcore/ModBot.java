package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class ModBot {

    private final Logger logger;
    private final Supplier<ModConfig> configSupplier;
    private final List<ListenerAdapter> listeners;
    private volatile Runnable readyCallback;
    private volatile JDA jda;
    private volatile boolean ready;
    private ScheduledExecutorService rotationExecutor;
    private int rotationIndex;
    private IntSupplier onlineSupplier = () -> 0;
    private IntSupplier maxSupplier = () -> 0;

    public ModBot(Logger logger, Supplier<ModConfig> configSupplier, List<ListenerAdapter> listeners) {
        this.logger = logger;
        this.configSupplier = configSupplier;
        this.listeners = List.copyOf(listeners);
    }

    public void attachCounts(IntSupplier online, IntSupplier max) {
        this.onlineSupplier = online;
        this.maxSupplier = max;
    }

    public void setReadyCallback(Runnable readyCallback) {
        this.readyCallback = readyCallback;
    }

    public void addListener(Object listener) {
        JDA current = jda;
        if (current != null && listener != null) {
            current.addEventListener(listener);
        }
    }

    public void removeListener(Object listener) {
        JDA current = jda;
        if (current != null && listener != null) {
            current.removeEventListener(listener);
        }
    }

    public synchronized boolean connect() {
        if (isConnected()) return true;
        if (jda != null) disconnect();
        ready = false;
        ModConfig config = configSupplier.get();
        String token = config.getString("bot.token", "");
        if (token == null || token.isBlank() || token.equals("YOUR_BOT_TOKEN_HERE")) {
            logger.warning("No bot token configured. Set bot.token in config/zdiscord/config.yml.");
            return false;
        }
        String guildId = config.getString("bot.guild-id", "");
        if (guildId == null || guildId.isBlank() || guildId.equals("YOUR_GUILD_ID_HERE")) {
            logger.warning("No guild-id configured. Set bot.guild-id in config/zdiscord/config.yml.");
            return false;
        }
        try {
            Long.parseLong(guildId.trim());
        } catch (NumberFormatException failure) {
            logger.severe("bot.guild-id is not a valid Discord snowflake: '" + guildId + "'.");
            return false;
        }
        try {
            JDABuilder builder = JDABuilder.createDefault(token);
            builder.enableIntents(GatewayIntent.GUILD_MESSAGES, GatewayIntent.GUILD_MEMBERS,
                    GatewayIntent.MESSAGE_CONTENT, GatewayIntent.GUILD_MESSAGE_REACTIONS,
                    GatewayIntent.GUILD_VOICE_STATES);
            builder.setStatus(OnlineStatus.ONLINE);
            for (ListenerAdapter listener : listeners) {
                builder.addEventListeners(listener);
            }
            builder.addEventListeners(new ListenerAdapter() {
                @Override
                public void onReady(ReadyEvent event) {
                    if (event.getJDA() != jda) return;
                    if (guild() == null) {
                        logger.severe("The bot cannot access the configured guild. Invite it to that server first.");
                        return;
                    }
                    logger.info("Connected to Discord as " + event.getJDA().getSelfUser().getName() + ".");
                    ready = true;
                    updateActivity();
                    startRotation();
                    Runnable cb = readyCallback;
                    if (cb != null) cb.run();
                }
            });
            jda = builder.build();
            long deadline = System.currentTimeMillis() + 20_000L;
            while (jda.getStatus() != JDA.Status.CONNECTED
                    && !ready
                    && System.currentTimeMillis() < deadline) {
                JDA.Status status = jda.getStatus();
                if (status == JDA.Status.FAILED_TO_LOGIN || status == JDA.Status.SHUTDOWN
                        || status == JDA.Status.DISCONNECTED) {
                    break;
                }
                Thread.sleep(100L);
            }
            if (!ready && jda.getStatus() != JDA.Status.CONNECTED) {
                JDA.Status status = jda.getStatus();
                if (status == JDA.Status.FAILED_TO_LOGIN || status == JDA.Status.SHUTDOWN
                        || status == JDA.Status.DISCONNECTED) {
                    logger.severe("Discord connection failed (status: " + status + ").");
                    disconnect();
                    return false;
                }
                logger.info("Discord gateway still connecting (status: " + status
                        + "); online modules will activate once ready.");
                return false;
            }
            return guild() != null;
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            disconnect();
            return false;
        } catch (RuntimeException failure) {
            logger.severe("Failed to connect to Discord: " + failure.getMessage());
            disconnect();
            return false;
        }
    }

    public void updateActivity() {
        JDA current = jda;
        if (current == null) return;
        ModConfig config = configSupplier.get();
        String type = config.getString("bot.activity.type", "WATCHING").toUpperCase(Locale.ROOT);
        String template = currentActivityTemplate(config);
        String text = template
                .replace("%online%", String.valueOf(onlineSupplier.getAsInt()))
                .replace("%max%", String.valueOf(maxSupplier.getAsInt()));
        Activity activity = switch (type) {
            case "PLAYING" -> Activity.playing(text);
            case "LISTENING" -> Activity.listening(text);
            case "COMPETING" -> Activity.competing(text);
            default -> Activity.watching(text);
        };
        current.getPresence().setActivity(activity);
    }

    private String currentActivityTemplate(ModConfig config) {
        String fallback = config.getString("bot.activity.text", "%online% players online");
        List<String> rotation = activityRotation(config);
        if (rotation.isEmpty()) return fallback;
        return rotation.get(Math.floorMod(rotationIndex, rotation.size()));
    }

    private List<String> activityRotation(ModConfig config) {
        List<String> entries = new ArrayList<>();
        for (String entry : config.getStringList("bot.activity.rotation")) {
            if (entry != null && !entry.isBlank()) entries.add(entry);
        }
        return entries;
    }

    public synchronized void startRotation() {
        stopRotation();
        if (jda == null) return;
        ModConfig config = configSupplier.get();
        if (activityRotation(config).isEmpty()) return;
        long seconds = Math.max(5L, config.getInt("bot.activity.rotation-interval-seconds", 30));
        rotationExecutor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "ZDiscord-Mod-Activity");
            thread.setDaemon(true);
            return thread;
        });
        rotationExecutor.scheduleWithFixedDelay(() -> {
            synchronized (this) {
                List<String> rotation = activityRotation(configSupplier.get());
                if (!rotation.isEmpty()) {
                    rotationIndex = (rotationIndex + 1) % rotation.size();
                }
            }
            updateActivity();
        }, seconds, seconds, TimeUnit.SECONDS);
    }

    private void stopRotation() {
        if (rotationExecutor != null) {
            rotationExecutor.shutdownNow();
            rotationExecutor = null;
        }
    }

    public synchronized void shutdown() {
        stopRotation();
        disconnect();
    }

    private void disconnect() {
        ready = false;
        JDA current = jda;
        jda = null;
        if (current == null) return;
        try {
            current.shutdown();
            current.awaitShutdown(Duration.ofSeconds(5));
            current.shutdownNow();
        } catch (InterruptedException failure) {
            current.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public JDA getJda() {
        return jda;
    }

    public boolean isConnected() {
        JDA current = jda;
        return current != null && (current.getStatus() == JDA.Status.CONNECTED || ready);
    }

    public Guild guild() {
        JDA current = jda;
        if (current == null) return null;
        String guildId = configSupplier.get().getString("bot.guild-id", "");
        if (guildId == null || guildId.isBlank() || guildId.equals("YOUR_GUILD_ID_HERE")) return null;
        try {
            return current.getGuildById(guildId.trim());
        } catch (RuntimeException failure) {
            return null;
        }
    }

    public TextChannel channel(String configPath) {
        JDA current = jda;
        if (current == null) return null;
        String channelId = configSupplier.get().getString(configPath, "");
        return channelById(channelId);
    }

    public TextChannel channelById(String channelId) {
        JDA current = jda;
        if (current == null || channelId == null || channelId.isBlank()) return null;
        try {
            return current.getTextChannelById(channelId.trim());
        } catch (RuntimeException failure) {
            return null;
        }
    }

    public boolean sendPlain(String configPath, String text) {
        TextChannel channel = channel(configPath);
        return channel != null && sendPlainToChannel(channel, text);
    }

    public boolean sendPlainToChannelId(String channelId, String text) {
        TextChannel channel = channelById(channelId);
        return channel != null && sendPlainToChannel(channel, text);
    }

    private boolean sendPlainToChannel(TextChannel channel, String text) {
        if (text == null || text.isBlank()) return false;
        String content = text.length() <= 2000 ? text : text.substring(0, 1999) + "…";
        channel.sendMessage(content)
                .setAllowedMentions(Collections.emptyList())
                .queue(ignored -> { },
                        error -> logger.warning("Discord message failed: " + error.getMessage()));
        return true;
    }

    public boolean sendEmbed(String configPath, EmbedBuilder embed) {
        TextChannel channel = channel(configPath);
        if (channel == null || embed == null) return false;
        channel.sendMessageEmbeds(embed.build())
                .setAllowedMentions(Collections.emptyList())
                .queue(ignored -> { },
                        error -> logger.warning("Discord embed failed: " + error.getMessage()));
        return true;
    }

    public void retrieveMember(String discordId, Consumer<Member> success, Consumer<Throwable> failure) {
        Guild guild = guild();
        if (guild == null || discordId == null || discordId.isBlank()) {
            if (failure != null) failure.accept(new IllegalStateException("guild unavailable"));
            return;
        }
        Member cached = guild.getMemberById(discordId);
        if (cached != null) {
            success.accept(cached);
            return;
        }
        guild.retrieveMemberById(discordId).queue(success, failure);
    }
}
