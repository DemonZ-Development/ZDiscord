package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.util.HeadUtil;
import dev.demonz.zdiscord.util.ModLoaderRuntime;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.channel.ChannelDeleteEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleAddEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRoleRemoveEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.message.react.MessageReactionAddEvent;
import net.dv8tion.jda.api.events.message.react.MessageReactionRemoveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

public final class ModRuntime {

    private final Logger logger;
    private final String loaderName;
    private final String minecraftVersion;
    private final String version;
    private final Path configRoot;
    private final ModConfig config;
    private final ModMessages messages;
    private final ModStorage storage;
    private final ModAccountLinks links;
    private final ModWebhookManager webhooks;
    private final FestivalService festivals;
    private final RoleSyncService roleSync;
    private final ModStatusService statusService;
    private final ModPerformanceService performanceService;
    private final ModLiveStatsService liveStatsService;
    private final ModLeaderboardService leaderboardService;
    private final ModTicketService ticketService;
    private final ModStaffChatService staffChatService;
    private final ModConfessionService confessionService;
    private final ModConsoleService consoleService;
    private final ModAntiRaidService antiRaidService;
    private final ModCommandLoggerService commandLoggerService;
    private final ModFollowService followService;
    private final ModReactionRoleService reactionRoleService;
    private final ModVoiceStatusService voiceStatusService;
    private final ModCraftyAIService craftyAIService;
    private final ModSetupService setupService;
    private final ModSeasonalHuntService halloweenService;
    private final ModSeasonalHuntService winterService;
    private final ModBot bot;
    private final Set<UUID> dismissedUpdates = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean botReadyHandled = new AtomicBoolean();
    private volatile ModServerAdapter adapter;
    private volatile boolean running;
    private volatile String latestUpdate;
    private ScheduledExecutorService scheduler;

    public ModRuntime(Logger logger, String loaderName, String minecraftVersion,
                      String version, Path configRoot) {
        this.logger = logger;
        this.loaderName = loaderName;
        this.minecraftVersion = minecraftVersion;
        this.version = version;
        this.configRoot = configRoot;
        this.config = new ModConfig(configRoot, logger);
        this.messages = new ModMessages(configRoot, logger);
        this.storage = new ModStorage(configRoot, logger);
        this.storage.init();
        this.links = new ModAccountLinks(storage);
        this.webhooks = new ModWebhookManager(logger);
        this.festivals = new FestivalService(this);
        this.roleSync = new RoleSyncService(this);
        this.statusService = new ModStatusService(this);
        this.performanceService = new ModPerformanceService(this);
        this.liveStatsService = new ModLiveStatsService(this);
        this.leaderboardService = new ModLeaderboardService(this);
        this.ticketService = new ModTicketService(this);
        this.staffChatService = new ModStaffChatService(this);
        this.confessionService = new ModConfessionService(this);
        this.consoleService = new ModConsoleService(this);
        this.antiRaidService = new ModAntiRaidService(this);
        this.commandLoggerService = new ModCommandLoggerService(this);
        this.followService = new ModFollowService(this);
        this.reactionRoleService = new ModReactionRoleService(this);
        this.voiceStatusService = new ModVoiceStatusService(this);
        this.craftyAIService = new ModCraftyAIService(this);
        this.setupService = new ModSetupService(this);
        this.halloweenService = new ModSeasonalHuntService(this, "halloween", "halloween_kills",
                "Halloween", "Happy Halloween!", "10-31", "10-31", "#E67E22",
                "Graveyard King", "ambient.cave", "soul");
        this.winterService = new ModSeasonalHuntService(this, "winter", "winter_snowflakes",
                "Winter", "Happy Winter!", "12-15", "01-05", "#3498DB",
                "Winter Champion", "block.snow.place", "snowflake");
        this.bot = new ModBot(logger, () -> config, discordListeners());
        this.bot.attachCounts(
                () -> adapter == null ? 0 : adapter.onlineCount(),
                () -> adapter == null ? 0 : adapter.maxPlayers());
        this.bot.setReadyCallback(this::scheduleBotReady);
    }

    private List<ListenerAdapter> discordListeners() {
        List<ListenerAdapter> listeners = new ArrayList<>();
        listeners.add(new ListenerAdapter() {
            @Override
            public void onMessageReceived(MessageReceivedEvent event) {
                ticketService.onMessageReceived(event);
                if (consoleService.handleDiscordCommand(event)) return;
                if (staffChatService.handleDiscordMessage(event)) return;
                handleDiscordChat(event);
            }

            @Override
            public void onChannelDelete(ChannelDeleteEvent event) {
                ticketService.onChannelDelete(event);
            }

            @Override
            public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
                handleSlash(event);
            }

            @Override
            public void onButtonInteraction(ButtonInteractionEvent event) {
                if (setupService.handleButton(event)) return;
                if (ticketService.handleButton(event)) return;
                if (leaderboardService.handleButton(event)) return;
                followService.handleButton(event);
            }

            @Override
            public void onStringSelectInteraction(StringSelectInteractionEvent event) {
                if (setupService.handleStringSelect(event)) return;
                if (ticketService.handleSelect(event)) return;
                leaderboardService.handleSelect(event);
            }

            @Override
            public void onEntitySelectInteraction(EntitySelectInteractionEvent event) {
                setupService.handleEntitySelect(event);
            }

            @Override
            public void onModalInteraction(ModalInteractionEvent event) {
                setupService.handleModal(event);
            }

            @Override
            public void onMessageReactionAdd(MessageReactionAddEvent event) {
                reactionRoleService.handleReaction(event, true);
            }

            @Override
            public void onMessageReactionRemove(MessageReactionRemoveEvent event) {
                reactionRoleService.handleReaction(event, false);
            }

            @Override
            public void onGuildVoiceUpdate(GuildVoiceUpdateEvent event) {
                voiceStatusService.onVoiceUpdate(event);
            }

            @Override
            public void onGuildMemberRoleAdd(GuildMemberRoleAddEvent event) {
                if (matchesGuild(event.getGuild().getId())) {
                    roleSync.onDiscordRolesChanged(event.getGuild(), event.getMember(),
                            event.getRoles(), true);
                }
            }

            @Override
            public void onGuildMemberRoleRemove(GuildMemberRoleRemoveEvent event) {
                if (matchesGuild(event.getGuild().getId())) {
                    roleSync.onDiscordRolesChanged(event.getGuild(), event.getMember(),
                            event.getRoles(), false);
                }
            }
        });
        return listeners;
    }

    private boolean matchesGuild(String guildId) {
        String configured = config.getString("bot.guild-id", "");
        return configured != null && !configured.isBlank() && configured.trim().equals(guildId);
    }

    public synchronized void start(ModServerAdapter serverAdapter) {
        if (running) return;
        this.adapter = serverAdapter;
        running = true;
        botReadyHandled.set(false);
        scheduler = Executors.newScheduledThreadPool(3, task -> {
            Thread thread = new Thread(task, "ZDiscord-Mod-Scheduler");
            thread.setDaemon(true);
            return thread;
        });
        loadLocalModules();
        scheduler.execute(() -> {
            if (bot.connect()) scheduleBotReady();
        });
        scheduler.schedule(this::checkForUpdates, 15, TimeUnit.SECONDS);
        scheduler.scheduleWithFixedDelay(this::checkForUpdates, 5, 5, TimeUnit.HOURS);
        scheduler.scheduleWithFixedDelay(festivals::checkNow, 30, 30, TimeUnit.MINUTES);
        scheduler.scheduleWithFixedDelay(this::flushPlaytime, 60, 60, TimeUnit.SECONDS);
        int interval = roleSync.syncIntervalSeconds();
        if (interval > 0 && roleSync.isEnabled()) {
            scheduler.scheduleWithFixedDelay(roleSync::syncOnline,
                    interval, interval, TimeUnit.SECONDS);
        }
        festivals.checkNow();
        logger.info("ZDiscord v" + version + " starting on " + loaderName + " " + minecraftVersion + ".");
    }

    private void loadLocalModules() {
        festivals.loadSettings();
        roleSync.loadSettings();
        staffChatService.reload();
        commandLoggerService.reload();
        reactionRoleService.reload();
        craftyAIService.reload();
        antiRaidService.start();
        leaderboardService.start();
        halloweenService.start();
        winterService.start();
    }

    private void scheduleBotReady() {
        if (!running) return;
        ScheduledExecutorService current = scheduler;
        if (current != null && !current.isShutdown()) {
            current.execute(this::onBotReady);
        }
    }

    private void onBotReady() {
        if (!running || !botReadyHandled.compareAndSet(false, true)) return;
        registerSlashCommands();
        startOnlineModules();
        festivals.deliverPendingWishes();
        bot.updateActivity();
        logger.info("Discord connection established; online modules enabled.");
    }

    private void startOnlineModules() {
        statusService.start();
        performanceService.start();
        liveStatsService.start();
        ticketService.start();
        consoleService.start();
        voiceStatusService.start();
    }

    public synchronized void stop() {
        if (!running && scheduler == null && !bot.isConnected()) return;
        running = false;
        botReadyHandled.set(false);
        halloweenService.shutdown();
        winterService.shutdown();
        craftyAIService.close();
        statusService.shutdown();
        performanceService.shutdown();
        liveStatsService.shutdown();
        leaderboardService.shutdown();
        ticketService.shutdown();
        staffChatService.shutdown();
        consoleService.shutdown();
        antiRaidService.shutdown();
        voiceStatusService.shutdown();
        webhooks.shutdown();
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        bot.shutdown();
        storage.shutdown();
        logger.info("ZDiscord shut down.");
    }

    public void runAsync(Runnable task) {
        ScheduledExecutorService current = scheduler;
        if (current != null && !current.isShutdown()) {
            current.execute(task);
        } else {
            task.run();
        }
    }

    public ScheduledFuture<?> scheduleOnce(Runnable task, long delay, TimeUnit unit) {
        ScheduledExecutorService current = scheduler;
        if (current == null || current.isShutdown()) return null;
        return current.schedule(task, delay, unit);
    }

    public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long initialDelay, long period, TimeUnit unit) {
        ScheduledExecutorService current = scheduler;
        if (current == null || current.isShutdown()) return null;
        return current.scheduleWithFixedDelay(task, initialDelay, period, unit);
    }

    public synchronized void reloadAll() {
        config.reload();
        messages.reload();
        reloadModulesOnly();
        bot.updateActivity();
        festivals.checkNow();
        if (!bot.isConnected() && scheduler != null) {
            botReadyHandled.set(false);
            scheduler.execute(() -> {
                if (bot.connect()) scheduleBotReady();
            });
        }
        logger.info("Configuration reloaded.");
    }

    public synchronized void reloadModulesOnly() {
        loadLocalModules();
        if (bot.isConnected()) {
            startOnlineModules();
        }
    }

    public boolean isRunning() {
        return running;
    }

    public Logger logger() {
        return logger;
    }

    public ModConfig config() {
        return config;
    }

    public ModMessages messages() {
        return messages;
    }

    public ModStorage storage() {
        return storage;
    }

    public ModAccountLinks links() {
        return links;
    }

    public FestivalService festivals() {
        return festivals;
    }

    public RoleSyncService roleSync() {
        return roleSync;
    }

    public ModLeaderboardService leaderboard() {
        return leaderboardService;
    }

    public ModTicketService tickets() {
        return ticketService;
    }

    public ModStaffChatService staffChat() {
        return staffChatService;
    }

    public ModConfessionService confessions() {
        return confessionService;
    }

    public ModAntiRaidService antiRaid() {
        return antiRaidService;
    }

    public ModCommandLoggerService commandLogger() {
        return commandLoggerService;
    }

    public ModVoiceStatusService voiceStatus() {
        return voiceStatusService;
    }

    public ModSeasonalHuntService halloween() {
        return halloweenService;
    }

    public ModSeasonalHuntService winter() {
        return winterService;
    }

    public ModBot bot() {
        return bot;
    }

    public ModServerAdapter adapter() {
        return adapter;
    }

    public String version() {
        return version;
    }

    public String loaderName() {
        return loaderName;
    }

    public String minecraftVersion() {
        return minecraftVersion;
    }

    public void flushPlaytime() {
        leaderboardService.flushAllPlaytime();
    }

    public void dismissUpdate(UUID playerId) {
        if (playerId != null) dismissedUpdates.add(playerId);
    }

    public String checkPreLogin(UUID playerId, String playerName, boolean isAdmin) {
        if (!running || playerId == null) return null;
        String raidKick = antiRaidService.checkPreLogin(playerId, isAdmin);
        if (raidKick != null) return raidKick;
        if (config.getBoolean("linking.required", false) && !isAdmin) {
            ModServerAdapter current = adapter;
            if (current == null || !current.hasPermission(playerId, "zdiscord.bypass.link")) {
                if (links.discord(playerId) == null) {
                    String code = links.code(playerId, true);
                    if (code != null) {
                        return messages.get("link-login-required", "%code%", code);
                    }
                }
            }
        }
        return null;
    }

    public boolean onChat(UUID playerId, String playerName, String message) {
        if (!running || message == null || message.isBlank()) return false;
        if (staffChatService.isToggled(playerId)) {
            staffChatService.sendFromMinecraft(playerId, playerName, message);
            return true;
        }
        if (!config.getBoolean("chat.enabled", true)) return false;
        String text = ModMessages.stripLegacy(message.trim());
        TextChannel channel = bot.channel("channels.chat");
        if (channel == null) return false;
        if (config.getBoolean("chat.use-webhooks", true)) {
            String displayName = playerName;
            String avatar = avatarUrl(playerId, playerName, HeadUtil.SIZE_MEDIUM);
            String discordId = links.discord(playerId);
            if (discordId != null) {
                Guild guild = bot.guild();
                Member member = guild == null ? null : guild.getMemberById(discordId);
                if (member != null) {
                    if (config.getBoolean("chat.prefer-linked-name", true)) {
                        displayName = member.getEffectiveName();
                    }
                    if (config.getBoolean("chat.prefer-linked-avatar", true)) {
                        avatar = member.getEffectiveAvatarUrl();
                    }
                }
            }
            String webhookName = config.getString("chat.webhook-name", "%displayname%")
                    .replace("%displayname%", displayName)
                    .replace("%player%", playerName);
            webhooks.sendMessage(channel, webhookName, avatar, text);
        } else {
            bot.sendPlain("channels.chat", playerName + ": " + text);
        }
        return false;
    }

    private void handleDiscordChat(MessageReceivedEvent event) {
        if (!running || !event.isFromGuild() || event.getAuthor().isBot() || event.isWebhookMessage()) return;
        if (!config.getBoolean("chat.enabled", true)) return;
        String configuredChannel = config.getString("channels.chat", "").trim();
        if (configuredChannel.isEmpty() || configuredChannel.startsWith("YOUR_")) return;
        if (!configuredChannel.equals(event.getChannel().getId())) return;
        ModServerAdapter current = adapter;
        if (current == null) return;
        String name = event.getMember() == null
                ? event.getAuthor().getName() : event.getMember().getEffectiveName();
        String msgText = ModMessages.stripLegacy(event.getMessage().getContentDisplay());
        String format = config.getString("chat.minecraft-format",
                "&9[Discord] &b%name% &8> &f%message%");
        String formatted = ModMessages.translateLegacy(format
                .replace("%name%", ModMessages.stripLegacy(name))
                .replace("%message%", msgText));
        if (config.getBoolean("chat.show-replies", true)) {
            Message ref = event.getMessage().getReferencedMessage();
            if (ref != null) {
                int maxLen = Math.max(10, config.getInt("chat.reply-preview-length", 60));
                String refText = ModColorUtil.limit(ModMessages.stripLegacy(ref.getContentDisplay()), maxLen);
                String replyFormat = config.getString("chat.reply-format",
                        "&7Replying to &b%reply_name%&7: &f%reply_message%");
                formatted = ModMessages.translateLegacy(replyFormat
                        .replace("%reply_name%", ModMessages.stripLegacy(ref.getAuthor().getName()))
                        .replace("%reply_message%", refText)) + "\n" + formatted;
            }
        }
        List<ModServerAdapter.ClickableLink> attachments = new ArrayList<>();
        if (config.getBoolean("chat.show-attachments", true)) {
            String labelTemplate = config.getString("chat.attachment-text",
                    "&e[Attachment] &7(Click to open)");
            for (Message.Attachment attachment : event.getMessage().getAttachments()) {
                if (ModColorUtil.isWebUrl(attachment.getUrl())) {
                    String label = ModMessages.translateLegacy(
                            labelTemplate.replace("%filename%", attachment.getFileName()));
                    attachments.add(ModServerAdapter.ClickableLink.openUrl(label, attachment.getUrl()));
                }
            }
        }
        if (attachments.isEmpty()) {
            current.broadcastChat(formatted);
        } else {
            current.broadcastClickable(formatted, attachments);
        }
    }

    public void onJoin(UUID playerId, String playerName) {
        if (!running || playerId == null) return;
        storage.storePlayerName(playerId, playerName);
        if (antiRaidService.onPlayerJoin(playerId)) return;
        long now = System.currentTimeMillis();
        boolean firstJoin = storage.getFirstJoin(playerId) == 0;
        storage.setFirstJoin(playerId, now);
        storage.setLastSeen(playerId, now);
        storage.incrementSessions(playerId);
        leaderboardService.onPlayerJoin(playerId);
        sendEventEmbed("join", playerId, playerName, null, firstJoin, 0);
        if (firstJoin) {
            String welcome = config.getString("events.join.first-join-message", "");
            if (!welcome.isBlank() && adapter != null) {
                adapter.sendToPlayer(playerId,
                        ModMessages.translateLegacy(welcome.replace("%player%", playerName)));
            }
        }
        if (config.getBoolean("role-sync.sync-on-join", true)) {
            roleSync.syncPlayer(playerId);
        }
        followService.onPlayerJoin(playerId, playerName);
        voiceStatusService.refreshPlayer(playerId, playerName);
        festivals.greetOnJoin(playerId);
        halloweenService.greetPlayer(playerId);
        winterService.greetPlayer(playerId);
        if (isUpdateAvailable() && !config.getBoolean("misc.update-silent", false)
                && !dismissedUpdates.contains(playerId)) {
            ModServerAdapter current = adapter;
            if (current != null && current.isAdmin(playerId)) {
                current.sendClickableToPlayer(playerId,
                        "\u00a7b[ZDiscord] \u00a7fUpdate available: \u00a77v" + version
                                + " \u00a78-> \u00a7av" + latestUpdate,
                        List.of(
                                ModServerAdapter.ClickableLink.openUrl("\u00a7e[Download]",
                                        ModUpdateChecker.pageUrl()),
                                ModServerAdapter.ClickableLink.command("\u00a78[Dismiss]",
                                        "/zdiscord update dismiss")));
            }
        }
        scheduleOnce(bot::updateActivity, 1, TimeUnit.SECONDS);
    }

    public void onQuit(UUID playerId, String playerName) {
        if (!running || playerId == null) return;
        staffChatService.clearToggle(playerId);
        leaderboardService.onPlayerQuit(playerId);
        storage.setLastSeen(playerId, System.currentTimeMillis());
        int currentOnline = adapter == null ? 0 : adapter.onlineCount();
        sendEventEmbed("quit", playerId, playerName, null, false, Math.max(0, currentOnline - 1));
        scheduleOnce(bot::updateActivity, 1, TimeUnit.SECONDS);
    }

    public void onDeath(UUID victimId, String victimName, UUID killerId, String deathMessage) {
        if (!running) return;
        if (victimId != null) leaderboardService.incrementStat(victimId, "deaths");
        if (killerId != null && !killerId.equals(victimId)) {
            leaderboardService.incrementStat(killerId, "kills");
        }
        sendEventEmbed("death", victimId, victimName, deathMessage, false, 0);
    }

    public void onMobKill(UUID killerId, String killerName, String entityId,
                          boolean hostile, String gameMode, String world, boolean fromSpawner) {
        if (!running || killerId == null) return;
        halloweenService.recordMobKill(killerId, killerName, entityId, hostile, gameMode, world, fromSpawner);
        winterService.recordMobKill(killerId, killerName, entityId, hostile, gameMode, world, fromSpawner);
    }

    public void onCommand(String playerName, String rawCommand) {
        if (!running) return;
        commandLoggerService.onCommand(playerName, rawCommand);
    }

    public void onAdvancement(UUID playerId, String playerName, String title, String advancementId) {
        if (!running || playerId == null || advancementId == null) return;
        if (advancementId.contains("recipes/")) return;
        boolean genuinelyNew = storage.recordAdvancementUnlockIfNew(playerId, advancementId);
        if (!genuinelyNew) return;
        if (!bot.isConnected() || !config.getBoolean("events.advancement.enabled", true)) return;
        TextChannel channel = bot.channel("channels.achievements");
        if (channel == null) channel = bot.channel("channels.events");
        if (channel == null) channel = bot.channel("channels.chat");
        if (channel == null) return;

        int unlockers = storage.getAdvancementUnlockerCount(advancementId);
        int active = storage.getAdvancementActivePlayerCount();
        boolean showRarity = config.getBoolean("events.advancement.show-rarity", true);
        double threshold = config.getDouble("events.advancement.rarity-threshold", 0.25);
        boolean serverFirst = showRarity && unlockers <= 1;
        boolean rare = showRarity && active >= 5 && ((double) unlockers / (double) active) < threshold;

        int colorInt = ModColorUtil.parseHexInt(config.getString("events.advancement.color", "#F1C40F"), 0xF1C40F);
        if (rare) colorInt = 0xF1C40F;
        else if (serverFirst) colorInt = 0x2ECC71;

        String advTitle = title == null || title.isBlank() ? formatAdvancementId(advancementId) : title;
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(playerName + " earned an advancement", null,
                        avatarUrl(playerId, playerName, HeadUtil.SIZE_MEDIUM))
                .setTitle(ModColorUtil.limit(advTitle, 256))
                .setColor(colorInt)
                .setTimestamp(Instant.now());

        if (serverFirst) {
            embed.addField("Server First",
                    "**" + playerName + "** is the first player to unlock this advancement on the server.",
                    false);
        } else if (rare && active > 0) {
            int pct = (int) Math.round((unlockers * 100.0) / active);
            embed.addField("Rare achievement",
                    "Only **" + pct + "%** of players who've logged an advancement on this server have unlocked this one ("
                            + unlockers + " out of " + active + ").", false);
        } else if (active > 0) {
            int pct = (int) Math.round((unlockers * 100.0) / active);
            embed.addField("Unlocked by", pct + "% of players (" + unlockers + " of " + active + ")", true);
        }
        channel.sendMessageEmbeds(embed.build()).queue(ignored -> { }, err -> { });
    }

    private void sendEventEmbed(String type, UUID playerId, String playerName,
                                String deathMessage, boolean firstJoin, int adjustedOnline) {
        if (!config.getBoolean("events." + type + ".enabled", true)) return;
        String template = config.getString("events." + type + ".message", "");
        int rawOnline = adapter == null ? 0 : adapter.onlineCount();
        int online = "quit".equals(type) ? adjustedOnline : rawOnline;
        int max = adapter == null ? 0 : adapter.maxPlayers();
        String description = template
                .replace("%player%", playerName == null ? "" : playerName)
                .replace("%death_message%", deathMessage == null ? "" : deathMessage)
                .replace("%online%", String.valueOf(online))
                .replace("%previous_online%", String.valueOf(rawOnline))
                .replace("%max_players%", String.valueOf(max));
        if (description.isBlank()) {
            description = deathMessage != null ? deathMessage : playerName + " " + type;
        }
        boolean showFirst = "join".equals(type) && firstJoin
                && config.getBoolean("events.join.show-first-join-indicator", true);
        String defaultColor = switch (type) {
            case "join" -> "#2ECC71";
            case "quit" -> "#E74C3C";
            default -> "#95A5A6";
        };
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(playerName, null, avatarUrl(playerId, playerName, HeadUtil.SIZE_SMALL))
                .setTitle(switch (type) {
                    case "join" -> showFirst ? "Player Joined (first time)" : "Player Joined";
                    case "quit" -> "Player Left";
                    case "death" -> "Player Died";
                    default -> "ZDiscord";
                })
                .setDescription(ModColorUtil.limit(ModMessages.stripLegacy(description), 4096))
                .setColor(ModColorUtil.parseHex(config.getString("events." + type + ".color", defaultColor)))
                .setFooter("ZDiscord", resolveFooterIcon(type))
                .setTimestamp(Instant.now());
        bot.sendEmbed("channels.events", embed);
    }

    private String resolveFooterIcon(String type) {
        String specific = config.getString("events." + type + ".footer-icon", "").trim();
        if (ModColorUtil.isWebUrl(specific)) return specific;
        String shared = config.getString("events.footer-icon", "").trim();
        return ModColorUtil.isWebUrl(shared) ? shared : null;
    }

    public String avatarUrl(UUID uuid, String name, int size) {
        String format = config.getString("chat.avatar-url", "auto").trim();
        if (format.isEmpty() || "auto".equalsIgnoreCase(format)) {
            return HeadUtil.avatar(uuid, size);
        }
        return HeadUtil.resolve(format, uuid, name);
    }

    public String resolveName(UUID playerId) {
        if (playerId == null) return "Unknown";
        ModServerAdapter current = adapter;
        if (current != null) {
            Optional<String> name = current.offlinePlayerName(playerId);
            if (name.isPresent() && !name.get().isBlank()) return name.get();
        }
        String stored = storage.findPlayerName(playerId);
        return stored != null && !stored.isBlank() ? stored : "Unknown";
    }

    public UUID resolveUuid(String name) {
        if (name == null || name.isBlank()) return null;
        UUID online = findOnlineByName(name);
        if (online != null) return online;
        ModServerAdapter current = adapter;
        if (current != null) {
            Optional<UUID> cached = current.offlinePlayerId(name);
            if (cached.isPresent()) return cached.get();
        }
        return storage.findPlayerUuid(name);
    }

    public UUID findOnlineByName(String name) {
        ModServerAdapter current = adapter;
        if (current == null || name == null) return null;
        for (ModServerAdapter.OnlinePlayer player : current.onlinePlayers()) {
            if (player.name().equalsIgnoreCase(name)) return player.id();
        }
        return null;
    }

    public String linkCodeMessage(UUID playerId) {
        String code = links.code(playerId, false);
        if (code == null) return messages.get("link-already-linked");
        return messages.get("link-code-generated", "%code%", code);
    }

    public boolean processLink(String discordId, String discordName, String code) {
        if (!running) return false;
        ModAccountLinks.Change change = links.redeem(discordId, code);
        if (change == null) return false;
        UUID playerId = change.player();
        logger.info("Linked account: " + playerId + " <-> Discord " + discordId + " (" + discordName + ")");
        String roleId = config.getString("linking.linked-role", "").trim();
        if (ModColorUtil.isUsableSnowflake(roleId)) {
            bot.retrieveMember(discordId, member -> {
                Guild guild = bot.guild();
                if (guild == null) return;
                Role role = guild.getRoleById(roleId);
                if (role != null) {
                    guild.addRoleToMember(member, role).queue(ignored -> { },
                            error -> logger.warning("Failed to assign linked role: " + error.getMessage()));
                }
            }, error -> logger.warning("Could not retrieve linked member: " + error.getMessage()));
        }
        ModServerAdapter current = adapter;
        if (current != null) {
            String name = resolveName(playerId);
            for (String reward : config.getStringList("linking.rewards")) {
                if (reward == null || reward.isBlank()) continue;
                current.dispatchConsole(reward.replace("%player%", name)
                        .replace("%uuid%", playerId.toString()));
            }
        }
        roleSync.onLinked(playerId, discordId);
        return true;
    }

    public boolean unlinkPlayer(UUID playerId) {
        if (playerId == null) return false;
        String discordId = links.unlink(playerId);
        if (discordId == null) return false;
        logger.info("Unlinked account: " + playerId + " (Discord " + discordId + ")");
        roleSync.onUnlinked(playerId, discordId);
        return true;
    }

    public boolean unlinkByDiscord(String discordId) {
        if (discordId == null || discordId.isBlank()) return false;
        UUID playerId = links.player(discordId);
        return playerId != null && unlinkPlayer(playerId);
    }

    public boolean isUpdateAvailable() {
        return latestUpdate != null && ModUpdateChecker.isNewer(latestUpdate, version);
    }

    public String manualUpdateCheck() {
        String latest = ModUpdateChecker.fetchLatestSync(version, loaderName, minecraftVersion);
        if (latest == null) return "\u00a7bZDiscord \u00a78> \u00a7cCould not reach DemonZ or Modrinth.";
        latestUpdate = latest;
        if (ModUpdateChecker.isNewer(latest, version)) {
            return "\u00a7bZDiscord \u00a78> \u00a7eUpdate available: \u00a7av" + latest
                    + " \u00a77(" + ModUpdateChecker.pageUrl() + ")";
        }
        return "\u00a7bZDiscord \u00a78> \u00a7aYou are on the latest version (v" + version + ").";
    }

    private void checkForUpdates() {
        if (!running || !config.getBoolean("misc.update-checker", true)) return;
        String latest = ModUpdateChecker.fetchLatestSync(version, loaderName, minecraftVersion);
        if (latest == null || !running) return;
        latestUpdate = latest;
        if (ModUpdateChecker.isNewer(latest, version)) {
            logger.warning("A new version of ZDiscord is available: v" + latest
                    + " (" + ModUpdateChecker.pageUrl() + ")");
            if (!config.getBoolean("misc.update-silent", false)) {
                String channelId = config.getString("misc.update-channel", "").trim();
                if (ModColorUtil.isUsableSnowflake(channelId)) {
                    bot.sendPlainToChannelId(channelId,
                            "ZDiscord update available: v" + latest + " is ready (you are on v"
                                    + version + "). " + ModUpdateChecker.pageUrl());
                }
            }
        }
    }

    public String sendCustomEmbed(String title, String description) {
        if (!bot.isConnected()) return "\u00a7bZDiscord \u00a78> \u00a7cDiscord bot is offline.";
        TextChannel channel = bot.channel("channels.events");
        if (channel == null) channel = bot.channel("channels.chat");
        if (channel == null) return "\u00a7bZDiscord \u00a78> \u00a7cNo target channel configured.";
        channel.sendMessageEmbeds(new EmbedBuilder()
                .setTitle(ModColorUtil.limit(title, 256))
                .setDescription(ModColorUtil.limit(description, 4096))
                .setColor(ModColorUtil.parseHex("#5865F2"))
                .setTimestamp(Instant.now())
                .build()).queue(ignored -> { }, err -> { });
        return "\u00a7bZDiscord \u00a78> \u00a7aEmbed sent to #" + channel.getName() + ".";
    }

    public String postTicketPanelFromCommand() {
        if (!bot.isConnected()) return "\u00a7bZDiscord \u00a78> \u00a7cDiscord bot is offline.";
        TextChannel channel = bot.channel("tickets.panel-channel");
        if (channel == null) return "\u00a7bZDiscord \u00a78> \u00a7cNo tickets.panel-channel configured.";
        return ticketService.postPanel(channel)
                ? "\u00a7bZDiscord \u00a78> \u00a7aTicket panel posted in #" + channel.getName() + "."
                : "\u00a7bZDiscord \u00a78> \u00a7cNo ticket categories configured.";
    }

    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("\u00a7bZDiscord \u00a78| \u00a77" + loaderName + " " + minecraftVersion
                + " \u00a78| \u00a77v" + version);
        lines.add("  \u00a77Discord bot: " + (bot.isConnected() ? "\u00a7aOnline" : "\u00a7cOffline"));
        ModServerAdapter current = adapter;
        if (current != null) {
            lines.add("  \u00a77Players: \u00a7f" + current.onlineCount() + "/" + current.maxPlayers());
            lines.add("  \u00a77TPS: \u00a7f" + String.format(Locale.ROOT, "%.1f", current.tps()));
            ModLoaderRuntime rt = current.loaderRuntime();
            if (rt.hasDetails()) {
                lines.add("  \u00a77Runtime: \u00a7f" + rt.summary());
            }
        }
        lines.add("  \u00a77Lockdown: " + (antiRaidService.isLockdownActive() ? "\u00a7cActive" : "\u00a7aOff"));
        var next = festivals.nextStatus();
        if (next != null) {
            lines.add("  \u00a77Next festival: \u00a7b" + next.festival().name() + " \u00a77on \u00a7f"
                    + next.date() + " \u00a77(" + next.daysUntil() + "d)");
        }
        if (isUpdateAvailable()) {
            lines.add("  \u00a7eUpdate available: \u00a7av" + latestUpdate);
        }
        return lines;
    }

    public List<String> diagnosticsLines() {
        List<String> lines = new ArrayList<>(statusLines());
        lines.add("  \u00a77Storage: \u00a7f" + storage.getTypeName());
        lines.add("  \u00a77Config schema: \u00a7fv" + config.version());
        lines.add("  \u00a77Webhooks cached: \u00a7f" + webhooks.webhookCount());
        lines.add("  \u00a77Reaction roles: \u00a7f" + reactionRoleService.mappingCount());
        lines.add("  \u00a77LuckPerms: " + (roleSync.isLuckPermsAvailable() ? "\u00a7aInstalled" : "\u00a77Not installed"));
        lines.add("  \u00a77Halloween active: \u00a7f" + halloweenService.isActive());
        lines.add("  \u00a77Winter active: \u00a7f" + winterService.isActive());
        return lines;
    }

    public String writeDump() {
        Path dumpFile = configRoot.resolve("zdiscord").resolve("diagnostics-dump.txt");
        List<String> lines = new ArrayList<>();
        lines.add("ZDiscord diagnostics " + Instant.now());
        for (String line : diagnosticsLines()) lines.add(ModMessages.stripLegacy(line));
        try {
            Files.createDirectories(dumpFile.getParent());
            Files.writeString(dumpFile, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
            return "\u00a7bZDiscord \u00a78> \u00a7aDiagnostics written to " + dumpFile;
        } catch (IOException failure) {
            return "\u00a7bZDiscord \u00a78> \u00a7cFailed to write dump: " + failure.getMessage();
        }
    }

    public List<String> festivalLines(String singleId) {
        List<String> lines = new ArrayList<>();
        if (singleId != null && !singleId.isBlank() && !singleId.equalsIgnoreCase("status")) {
            var status = festivals.statusFor(singleId);
            if (status == null) {
                lines.add(messages.get("festival-usage"));
                return lines;
            }
            lines.add(festivalEntry(status));
            return lines;
        }
        var statuses = festivals.statuses();
        if (statuses.isEmpty()) {
            lines.add(messages.get("festival-disabled"));
            return lines;
        }
        var next = statuses.get(0);
        lines.add(messages.get("festival-status",
                "%festival%", next.festival().name(),
                "%date%", next.date() == null ? "unknown" : next.date().toString(),
                "%days%", Long.toString(next.daysUntil()),
                "%unit%", next.daysUntil() == 1 ? "day" : "days"));
        for (var status : statuses) {
            lines.add(festivalEntry(status));
        }
        return lines;
    }

    private String festivalEntry(FestivalService.Status status) {
        String unit = status.daysUntil() == 1 ? "day" : "days";
        String state = switch (status.state()) {
            case FESTIVAL_DAY -> messages.get("festival-state-today");
            case COUNTDOWN -> messages.get("festival-state-countdown",
                    "%days%", Long.toString(status.daysUntil()), "%unit%", unit);
            case UPCOMING -> messages.get("festival-state-upcoming",
                    "%days%", Long.toString(status.daysUntil()), "%unit%", unit);
        };
        return messages.get("festival-entry",
                "%festival%", status.festival().name(),
                "%date%", status.date() == null ? "unknown" : status.date().toString(),
                "%state%", state);
    }

    public List<String> roleLines(String action, String targetName) {
        if (!roleSync.isEnabled()) return List.of(messages.get("role-sync-disabled"));
        String normalized = action == null || action.isBlank() ? "status" : action.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "status" -> {
                List<String> lines = new ArrayList<>();
                lines.add(messages.get("role-sync-status",
                        "%mappings%", Integer.toString(roleSync.mappingCount()),
                        "%luckperms%", roleSync.isLuckPermsAvailable() ? "installed" : "missing",
                        "%interval%", Integer.toString(roleSync.syncIntervalSeconds())));
                if (!roleSync.isLuckPermsAvailable()) {
                    lines.add(messages.get("role-sync-luckperms-missing"));
                }
                yield lines;
            }
            case "list" -> {
                if (roleSync.mappings().isEmpty()) yield List.of(messages.get("role-sync-empty"));
                List<String> lines = new ArrayList<>();
                for (var mapping : roleSync.mappings()) {
                    lines.add(messages.get("role-sync-entry",
                            "%role%", mapping.discordRoleId(),
                            "%group%", mapping.luckPermsGroup(),
                            "%direction%", mapping.direction().name().toLowerCase(Locale.ROOT)));
                }
                yield lines;
            }
            case "sync" -> {
                if (targetName == null || targetName.isBlank()) {
                    yield List.of(messages.get("role-sync-syncing-online",
                            "%count%", Integer.toString(roleSync.syncOnline())));
                }
                UUID target = resolveUuid(targetName);
                if (target == null || links.discord(target) == null) {
                    yield List.of(messages.get("role-sync-no-linked", "%player%", targetName));
                }
                yield List.of(roleSync.syncPlayer(target)
                        ? messages.get("role-sync-synced", "%player%", targetName)
                        : messages.get("role-sync-no-linked", "%player%", targetName));
            }
            default -> List.of(messages.get("role-sync-usage"));
        };
    }

    private void registerSlashCommands() {
        Guild guild = bot.guild();
        if (guild == null) return;
        guild.updateCommands().addCommands(
                Commands.slash("status", "View the Minecraft server status"),
                Commands.slash("crafty", "Ask CraftyAI a Minecraft or community question")
                        .addOption(OptionType.STRING, "question", "Your question (sent to CraftyAI)", true),
                Commands.slash("players", "View online players"),
                Commands.slash("tps", "View server performance (TPS and memory)"),
                Commands.slash("link", "Link your Discord account to Minecraft")
                        .addOption(OptionType.STRING, "code", "Your link code from /zdiscord link", true),
                Commands.slash("ticket", "Create a support ticket")
                        .addOption(OptionType.STRING, "subject", "Ticket subject", true),
                Commands.slash("panel", "(Re)post the ticket panel in this channel"),
                Commands.slash("leaderboard", "View player leaderboards")
                        .addOption(OptionType.STRING, "stat", "Stat to view (kills, deaths, playtime)", true),
                Commands.slash("setup", "Open the ZDiscord setup wizard"),
                Commands.slash("profile", "View a Minecraft player's profile card")
                        .addOption(OptionType.STRING, "player", "Player name (omit for yourself)", false),
                Commands.slash("seen", "When was a player last online?")
                        .addOption(OptionType.STRING, "player", "Player name", true),
                Commands.slash("following", "List the Minecraft players you follow"),
                Commands.slash("confess", "Post an anonymous confession to the confessions channel")
                        .addOption(OptionType.STRING, "message", "What do you want to confess?", true),
                Commands.slash("unfollow", "Stop following a Minecraft player")
                        .addOption(OptionType.STRING, "player", "Player name to unfollow", true),
                Commands.slash("unlink", "Unlink your Discord account from Minecraft"),
                Commands.slash("halloween", "Halloween event status and standings"),
                Commands.slash("winter", "Winter event status and standings"),
                Commands.slash("festivals", "Upcoming festival countdowns"))
                .queue(success -> logger.info("Registered " + success.size() + " slash commands."),
                        error -> logger.warning("Failed to register slash commands: " + error.getMessage()));
    }

    private void handleSlash(SlashCommandInteractionEvent event) {
        switch (event.getName()) {
            case "status" -> handleSlashStatus(event);
            case "crafty" -> craftyAIService.handle(event);
            case "players" -> handleSlashPlayers(event);
            case "tps" -> handleSlashTps(event);
            case "link" -> {
                String code = event.getOption("code").getAsString();
                boolean success = running && processLink(event.getUser().getId(), event.getUser().getName(), code);
                event.reply(success
                        ? "Your Discord account has been linked to your Minecraft account."
                        : "Invalid or expired link code. Run `/zdiscord link` in Minecraft first.")
                        .setEphemeral(true).queue();
            }
            case "unlink" -> {
                boolean unlinked = running && unlinkByDiscord(event.getUser().getId());
                event.reply(unlinked
                        ? "Your Discord account has been unlinked."
                        : "Your Discord account is not linked.")
                        .setEphemeral(true).queue();
            }
            case "ticket" -> {
                String subject = event.getOption("subject") == null ? "Support"
                        : event.getOption("subject").getAsString();
                ticketService.createTicketFromSlash(event.getUser(), subject, event);
            }
            case "panel" -> handleSlashPanel(event);
            case "leaderboard" -> {
                String stat = event.getOption("stat") == null ? "kills"
                        : event.getOption("stat").getAsString();
                leaderboardService.sendLeaderboard(event, stat);
            }
            case "setup" -> setupService.handleSlash(event);
            case "profile" -> handleSlashProfile(event);
            case "seen" -> handleSlashSeen(event);
            case "following" -> handleSlashFollowing(event);
            case "confess" -> {
                String msg = event.getOption("message") == null ? ""
                        : event.getOption("message").getAsString();
                confessionService.postFromDiscord(event, msg);
            }
            case "unfollow" -> handleSlashUnfollow(event);
            case "halloween" -> halloweenService.handleSlash(event);
            case "winter" -> winterService.handleSlash(event);
            case "festivals" -> handleSlashFestivals(event);
            default -> { }
        }
    }

    private void handleSlashStatus(SlashCommandInteractionEvent event) {
        ModServerAdapter current = adapter;
        int online = current == null ? 0 : current.onlineCount();
        int max = current == null ? 0 : current.maxPlayers();
        double tps = current == null ? 20.0 : current.tps();
        StringBuilder players = new StringBuilder();
        if (current != null) {
            for (ModServerAdapter.OnlinePlayer player : current.onlinePlayers()) {
                if (players.length() > 0) players.append(", ");
                players.append(player.name());
            }
        }
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Server Status")
                .setColor(ModColorUtil.parseHex("#5865F2"))
                .addField("Players", online + "/" + max, true)
                .addField("TPS", String.format(Locale.ROOT, "%.1f", tps), true)
                .addField("Platform", loaderName + " " + minecraftVersion, true)
                .addField("ZDiscord", "v" + version, true)
                .addField("Bot ping", event.getJDA().getGatewayPing() + "ms", true)
                .setTimestamp(Instant.now());
        if (players.length() > 0) {
            embed.setDescription(ModColorUtil.limit(players.toString(), 4096));
        }
        event.replyEmbeds(embed.build()).queue();
    }

    private void handleSlashPlayers(SlashCommandInteractionEvent event) {
        ModServerAdapter current = adapter;
        int online = current == null ? 0 : current.onlineCount();
        int max = current == null ? 0 : current.maxPlayers();
        String names = current == null ? "" : String.join("\n",
                current.onlinePlayers().stream().map(ModServerAdapter.OnlinePlayer::name).sorted().toList());
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Online Players (" + online + "/" + max + ")")
                .setDescription(names.isEmpty() ? "No players are currently online." : ModColorUtil.limit(names, 4096))
                .setColor(ModColorUtil.parseHex("#2ECC71"))
                .setTimestamp(Instant.now());
        event.replyEmbeds(embed.build()).queue();
    }

    private void handleSlashTps(SlashCommandInteractionEvent event) {
        ModServerAdapter current = adapter;
        double[] tps = current == null ? new double[]{20.0, 20.0, 20.0} : current.tpsHistory();
        Runtime jvm = Runtime.getRuntime();
        long usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1024 / 1024;
        long maxMb = jvm.maxMemory() / 1024 / 1024;
        int memPct = maxMb > 0 ? (int) ((usedMb * 100.0) / maxMb) : 0;
        Color color = tps[0] >= 18.0 ? new Color(0x2ECC71) : tps[0] >= 15.0 ? new Color(0xF1C40F) : new Color(0xE74C3C);
        event.replyEmbeds(new EmbedBuilder()
                .setTitle("Server Performance")
                .setColor(color)
                .addField("TPS (1m / 5m / 15m)",
                        String.format(Locale.ROOT, "`%.2f` / `%.2f` / `%.2f`", tps[0], tps[1], tps[2]), true)
                .addField("Memory", usedMb + "MB / " + maxMb + "MB (" + memPct + "%)", true)
                .addField("Threads", String.valueOf(Thread.activeCount()), true)
                .setTimestamp(Instant.now())
                .build()).queue();
    }

    private void handleSlashPanel(SlashCommandInteractionEvent event) {
        if (event.getMember() == null || !event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            event.reply("You need **Administrator** permission to post the ticket panel.")
                    .setEphemeral(true).queue();
            return;
        }
        if (!(event.getChannel() instanceof TextChannel channel)) {
            event.reply("Run this command in a text channel.").setEphemeral(true).queue();
            return;
        }
        if (ticketService.postPanel(channel)) {
            event.reply("Ticket panel posted.").setEphemeral(true).queue();
        } else {
            event.reply("No ticket categories configured.").setEphemeral(true).queue();
        }
    }

    private void handleSlashProfile(SlashCommandInteractionEvent event) {
        String requested = event.getOption("player") == null ? null : event.getOption("player").getAsString().trim();
        UUID targetId = requested == null || requested.isEmpty()
                ? links.player(event.getUser().getId())
                : resolveUuid(requested);
        if (targetId == null) {
            event.reply(requested == null
                    ? "Link your account first or pass a player name."
                    : "Player `" + requested + "` was not found.").setEphemeral(true).queue();
            return;
        }
        String name = resolveName(targetId);
        boolean online = adapter != null && adapter.playerName(targetId).isPresent();
        long kills = leaderboardService.getStat(targetId, "kills");
        long deaths = leaderboardService.getStat(targetId, "deaths");
        long playSec = leaderboardService.getStat(targetId, "playtime");
        double kd = deaths > 0 ? Math.round((double) kills / deaths * 100.0) / 100.0 : kills;
        String discordId = links.discord(targetId);
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(ModMessages.stripLegacy(messages.getRaw("slash-profile-title")))
                .setAuthor(name + "  \u00b7  Player profile", "https://namemc.com/profile/" + targetId,
                        avatarUrl(targetId, name, HeadUtil.SIZE_SMALL))
                .setThumbnail(avatarUrl(targetId, name, HeadUtil.SIZE_LARGE))
                .setColor(ModColorUtil.parseHex(config.getString("profile.embed.color", "#9B59B6")))
                .addField("Identity", "**Name:** `" + name + "`\n**UUID:** `" + targetId
                        + "`\n**Status:** " + (online ? "Online" : "Offline"), false)
                .addField("Activity",
                        "**First seen:** " + ModColorUtil.formatTimestampRelative(storage.getFirstJoin(targetId))
                                + "\n**Last seen:** " + ModColorUtil.formatTimestampRelative(storage.getLastSeen(targetId))
                                + "\n**Sessions:** " + storage.getSessions(targetId)
                                + "\n**Playtime:** " + ModColorUtil.formatDuration(playSec)
                                + "\n" + (discordId != null ? "Linked to Discord" : "Not linked"), true)
                .addField("Combat", "**Kills:** " + kills + "\n**Deaths:** " + deaths
                        + "\n**K/D Ratio:** " + String.format(Locale.ROOT, "%.2f", kd), true)
                .addField("Achievements & Social",
                        "**Advancements:** " + storage.getPlayerAdvancementCount(targetId)
                                + "\n**Followers:** " + followService.followerCount(targetId), true)
                .setFooter("Requested by " + event.getUser().getName() + "  \u2022  ZDiscord v" + version)
                .setTimestamp(Instant.now());
        if (discordId != null) {
            embed.addField("Discord", "`" + discordId + "`", false);
        }
        boolean following = followService.isFollowing(targetId, event.getUser().getId());
        event.replyEmbeds(embed.build())
                .addComponents(ActionRow.of(following
                        ? followService.unfollowButton(targetId)
                        : followService.followButton(targetId)))
                .queue();
    }

    private void handleSlashSeen(SlashCommandInteractionEvent event) {
        String name = event.getOption("player").getAsString().trim();
        UUID targetId = resolveUuid(name);
        if (targetId == null) {
            event.reply("Player `" + name + "` has not been seen on this server.").setEphemeral(true).queue();
            return;
        }
        String display = resolveName(targetId);
        boolean online = adapter != null && adapter.playerName(targetId).isPresent();
        long lastSeen = storage.getLastSeen(targetId);
        event.replyEmbeds(new EmbedBuilder()
                .setTitle(ModMessages.stripLegacy(messages.getRaw("slash-seen-title")))
                .setColor(ModColorUtil.parseHex(online ? "#2ECC71" : "#95A5A6"))
                .setThumbnail(avatarUrl(targetId, display, HeadUtil.SIZE_MEDIUM))
                .setDescription(online
                        ? "**" + display + "** is currently online."
                        : "**" + display + "** was last seen " + ModColorUtil.formatTimestampRelative(lastSeen) + ".")
                .setTimestamp(Instant.now())
                .build()).queue();
    }

    private void handleSlashFollowing(SlashCommandInteractionEvent event) {
        Set<UUID> followed = followService.followedPlayers(event.getUser().getId());
        if (followed.isEmpty()) {
            event.reply("You are not following any players. Use `/profile` and hit **Follow**.")
                    .setEphemeral(true).queue();
            return;
        }
        StringBuilder desc = new StringBuilder();
        for (UUID uuid : followed) {
            if (desc.length() > 0) desc.append("\n");
            desc.append("\u2022 **").append(resolveName(uuid)).append("**");
        }
        event.replyEmbeds(new EmbedBuilder()
                .setTitle(ModMessages.stripLegacy(messages.getRaw("slash-following-title")))
                .setDescription(desc.toString())
                .setColor(ModColorUtil.parseHex("#9B59B6"))
                .setTimestamp(Instant.now())
                .build()).setEphemeral(true).queue();
    }

    private void handleSlashUnfollow(SlashCommandInteractionEvent event) {
        String name = event.getOption("player").getAsString().trim();
        UUID targetId = resolveUuid(name);
        if (targetId == null || !followService.isFollowing(targetId, event.getUser().getId())) {
            event.reply("You are not following `" + name + "`.").setEphemeral(true).queue();
            return;
        }
        followService.unfollow(targetId, event.getUser().getId());
        event.reply("You unfollowed **" + resolveName(targetId) + "**.").setEphemeral(true).queue();
    }

    private void handleSlashFestivals(SlashCommandInteractionEvent event) {
        event.deferReply().queue(hook -> {
            if (!running || !config.getBoolean("festivals.enabled", true)) {
                hook.sendMessage("Festivals are disabled in config.yml.").queue();
                return;
            }
            StringBuilder description = new StringBuilder();
            for (var status : festivals.statuses()) {
                if (description.length() > 0) description.append("\n");
                description.append("**").append(status.festival().name()).append("**")
                        .append(" - ").append(status.date()).append(" - ");
                switch (status.state()) {
                    case FESTIVAL_DAY -> description.append("today");
                    case COUNTDOWN, UPCOMING -> description.append("in ").append(status.daysUntil())
                            .append(status.daysUntil() == 1 ? " day" : " days");
                }
            }
            if (description.isEmpty()) description.append("No festivals configured.");
            hook.sendMessageEmbeds(new EmbedBuilder()
                    .setTitle("Festivals")
                    .setDescription(ModColorUtil.limit(ModMessages.stripLegacy(description.toString()), 4096))
                    .setColor(ModColorUtil.parseHex("#3498DB"))
                    .setTimestamp(Instant.now())
                    .build()).queue();
        });
    }

    private static String formatAdvancementId(String id) {
        String tail = id.contains("/") ? id.substring(id.lastIndexOf('/') + 1)
                : id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String[] words = tail.split("_");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) sb.append(word.substring(1));
        }
        return sb.length() == 0 ? "Advancement" : sb.toString();
    }
}
