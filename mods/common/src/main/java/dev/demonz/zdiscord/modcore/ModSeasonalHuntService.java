package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.PanelMessage;
import dev.demonz.zdiscord.modules.HalloweenHunt;
import dev.demonz.zdiscord.util.HalloweenEasterEgg;
import dev.demonz.zdiscord.util.HalloweenWindow;
import dev.demonz.zdiscord.util.HeadUtil;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.awt.Color;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ModSeasonalHuntService {

    private static final Set<String> BOSS_ENTITIES = Set.of("wither", "ender_dragon", "elder_guardian");
    private static final int MAX_ROWS = 25;
    private static final int BAR_LENGTH = 10;

    private final ModRuntime runtime;
    private final String section;
    private final String displayLabel;
    private final String greetingText;
    private final String defaultStart;
    private final String defaultEnd;
    private final String defaultColor;
    private final String defaultTrophy;
    private final String defaultSound;
    private final String defaultParticle;
    private final HalloweenHunt hunt;
    private final Map<UUID, LocalDate> greetedWindows = new ConcurrentHashMap<>();
    private volatile HalloweenEasterEgg engine;
    private volatile ZoneId zone = ZoneId.systemDefault();
    private volatile Color eventColor;
    private volatile List<Long> milestones = List.of();
    private volatile Set<String> allowedWorlds = Set.of();
    private volatile Set<String> excludedModes = Set.of("CREATIVE", "SPECTATOR");
    private volatile Set<String> allowedMobs = Set.of();
    private volatile boolean countSpawnerMobs;
    private volatile long bossMultiplier = 5;
    private volatile boolean active;
    private PanelMessage panel;
    private ScheduledFuture<?> panelTask;

    public ModSeasonalHuntService(ModRuntime runtime, String section, String tallyStat,
                                  String displayLabel, String greetingText,
                                  String defaultStart, String defaultEnd, String defaultColor,
                                  String defaultTrophy, String defaultSound, String defaultParticle) {
        this.runtime = runtime;
        this.section = section;
        this.displayLabel = displayLabel;
        this.greetingText = greetingText;
        this.defaultStart = defaultStart;
        this.defaultEnd = defaultEnd;
        this.defaultColor = defaultColor;
        this.defaultTrophy = defaultTrophy;
        this.defaultSound = defaultSound;
        this.defaultParticle = defaultParticle;
        this.eventColor = ModColorUtil.parseHex(defaultColor);
        this.hunt = new HalloweenHunt(runtime.storage(), tallyStat, section);
    }

    public synchronized void start() {
        shutdown();
        ModConfig config = runtime.config();
        if (!config.getBoolean(section + ".enabled", true)) return;
        loadSettings();
        HalloweenWindow window = HalloweenWindow.parse(
                config.getString(section + ".window-start", defaultStart),
                config.getString(section + ".window-end", defaultEnd));
        engine = new HalloweenEasterEgg("ZDiscord-Mod",
                msg -> runtime.logger().info(msg),
                () -> { },
                window,
                new Phases(),
                zone,
                displayLabel,
                greetingText);
        engine.start();
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        active = false;
        stopPanel();
        if (engine != null) {
            engine.close();
            engine = null;
        }
    }

    private void loadSettings() {
        ModConfig config = runtime.config();
        String tz = config.getString(section + ".timezone", "server").trim();
        try {
            zone = tz.isEmpty() || tz.equalsIgnoreCase("server") ? ZoneId.systemDefault() : ZoneId.of(tz);
        } catch (DateTimeException ignored) {
            zone = ZoneId.systemDefault();
        }
        eventColor = ModColorUtil.parseHex(config.getString(section + ".color", defaultColor));
        bossMultiplier = Math.max(1L, config.getInt(section + ".boss-multiplier", 5));
        countSpawnerMobs = config.getBoolean(section + ".hunting.count-spawner-mobs", false);
        allowedWorlds = Set.copyOf(config.getStringList(section + ".hunting.worlds"));

        Set<String> modes = new HashSet<>();
        for (String m : config.getStringList(section + ".hunting.excluded-game-modes")) {
            if (m != null && !m.isBlank()) modes.add(m.trim().toUpperCase(Locale.ROOT));
        }
        if (modes.isEmpty()) modes = Set.of("CREATIVE", "SPECTATOR");
        excludedModes = Set.copyOf(modes);

        Set<String> mobs = new HashSet<>();
        for (String m : config.getStringList(section + ".hunting.mob-types")) {
            if (m != null && !m.isBlank()) mobs.add(m.trim().toLowerCase(Locale.ROOT));
        }
        allowedMobs = Set.copyOf(mobs);

        List<Long> parsedMilestones = new ArrayList<>();
        Object raw = config.raw(section + ".milestones");
        if (raw instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Number n && n.longValue() > 0) parsedMilestones.add(n.longValue());
            }
        }
        milestones = List.copyOf(parsedMilestones);
    }

    public boolean isActive() {
        return active && engine != null && engine.isWindowActive();
    }

    public long score(UUID playerId) {
        return hunt.score(playerId);
    }

    public List<Map.Entry<UUID, Long>> standings(int limit) {
        return hunt.standings(limit);
    }

    public void recordMobKill(UUID killerId, String killerName, String entityId,
                              boolean hostile, String gameMode, String world, boolean fromSpawner) {
        if (!isActive() || killerId == null || entityId == null) return;
        String cleanId = entityId.contains(":") ? entityId.substring(entityId.indexOf(':') + 1) : entityId;
        cleanId = cleanId.toLowerCase(Locale.ROOT);
        if ("player".equals(cleanId)) return;
        boolean boss = BOSS_ENTITIES.contains(cleanId);
        if (!hostile && !boss) return;
        if (gameMode != null && excludedModes.contains(gameMode.toUpperCase(Locale.ROOT))) return;
        if (!allowedWorlds.isEmpty() && (world == null || !allowedWorlds.contains(world))) return;
        if (!allowedMobs.isEmpty() && !allowedMobs.contains(cleanId)) return;
        if (fromSpawner && !countSpawnerMobs) return;

        long points = boss ? bossMultiplier : 1L;
        long before = hunt.score(killerId);
        long after = hunt.addScore(killerId, points);
        List<Long> crossed = HalloweenHunt.crossedMilestones(before, after, milestones);
        for (long milestone : crossed) {
            onMilestone(killerId, killerName, milestone);
        }
    }

    public void greetPlayer(UUID playerId) {
        if (!isActive() || playerId == null) return;
        ModConfig config = runtime.config();
        LocalDate start = startDate();
        if (start == null) return;
        LocalDate previous = greetedWindows.put(playerId, start);
        if (start.equals(previous)) return;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        if (config.getBoolean(section + ".greet-players", true)) {
            adapter.sendToPlayer(playerId, runtime.messages().get(section + "-in-game-greeting"));
        }
        if (config.getBoolean(section + ".cosmetics.enabled", false)) {
            if (config.getBoolean(section + ".cosmetics.join-title", true)) {
                adapter.sendTitle(playerId,
                        runtime.messages().getRaw(section + "-join-title"),
                        runtime.messages().getRaw(section + "-join-subtitle"),
                        10, 60, 20);
            }
            adapter.playSound(playerId,
                    config.getString(section + ".cosmetics.sound", defaultSound),
                    (float) config.getDouble(section + ".cosmetics.volume", 0.4),
                    (float) config.getDouble(section + ".cosmetics.pitch", 1.0));
        }
    }

    public List<String> commandLines(UUID viewerId, String arg) {
        if (!runtime.config().getBoolean(section + ".enabled", true)) {
            return List.of(runtime.messages().get(section + "-disabled"));
        }
        if (arg != null && arg.equalsIgnoreCase("top")) {
            return standingsLines();
        }
        List<String> lines = new ArrayList<>();
        LocalDate start = startDate();
        LocalDate end = endDate();
        if (isActive()) {
            lines.add(runtime.messages().get(section + "-status",
                    "%state%", runtime.messages().getRaw(section + "-state-active"),
                    "%date%", end == null ? "unknown" : end.toString()));
        } else {
            lines.add(runtime.messages().get(section + "-status",
                    "%state%", runtime.messages().getRaw(section + "-state-upcoming"),
                    "%date%", start == null ? "unknown" : start.toString()));
        }
        if (viewerId != null) {
            lines.add(runtime.messages().get(section + "-score",
                    "%points%", Long.toString(hunt.score(viewerId))));
        }
        return lines;
    }

    private List<String> standingsLines() {
        int topN = Math.max(1, Math.min(MAX_ROWS, runtime.config().getInt(section + ".top-n", 5)));
        List<Map.Entry<UUID, Long>> rows = hunt.standings(topN);
        List<String> lines = new ArrayList<>();
        lines.add(runtime.messages().get(section + "-top-header"));
        if (rows.isEmpty()) {
            lines.add(runtime.messages().get(section + "-empty"));
            return lines;
        }
        for (int i = 0; i < rows.size(); i++) {
            var entry = rows.get(i);
            lines.add(runtime.messages().get(section + "-top-entry",
                    "%rank%", Integer.toString(i + 1),
                    "%player%", runtime.resolveName(entry.getKey()),
                    "%points%", Long.toString(entry.getValue())));
        }
        return lines;
    }

    public void handleSlash(SlashCommandInteractionEvent event) {
        if (!runtime.config().getBoolean(section + ".enabled", true)) {
            event.reply("The " + displayLabel + " event is disabled in config.yml.").setEphemeral(true).queue();
            return;
        }
        event.replyEmbeds(buildStandingsEmbed().build()).queue();
    }

    private void onMilestone(UUID playerId, String playerName, long milestone) {
        ModConfig config = runtime.config();
        long currentScore = hunt.score(playerId);
        if (config.getBoolean(section + ".broadcasts.enabled", true) && runtime.adapter() != null) {
            runtime.adapter().broadcastChat(runtime.messages().get(section + "-in-game-milestone",
                    "%player%", playerName, "%milestone%", Long.toString(milestone)));
        }
        if (config.getBoolean(section + ".cosmetics.enabled", false)
                && config.getBoolean(section + ".cosmetics.milestone-effects", true)
                && runtime.adapter() != null) {
            runtime.adapter().spawnParticles(playerId,
                    config.getString(section + ".cosmetics.particle", defaultParticle),
                    config.getInt(section + ".cosmetics.particle-count", 12));
        }
        TextChannel channel = resolveChannel();
        if (channel != null) {
            channel.sendMessageEmbeds(new EmbedBuilder()
                    .setTitle(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-milestone-title")))
                    .setDescription(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-milestone"))
                            .replace("%player%", playerName)
                            .replace("%milestone%", Long.toString(milestone))
                            .replace("%points%", Long.toString(currentScore)))
                    .setColor(eventColor)
                    .setThumbnail(runtime.avatarUrl(playerId, playerName, HeadUtil.SIZE_SMALL))
                    .setFooter(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-footer")))
                    .setTimestamp(Instant.now())
                    .build()).queue(ignored -> { }, err -> { });
        }
    }

    private void startPanel() {
        stopPanel();
        if (!runtime.config().getBoolean(section + ".live-panel.enabled", true)) return;
        if (panel == null) {
            String file = section + "_panel.yml";
            panel = new PanelMessage(
                    runtime.storage().loadRootValue(file, "panel-message-id"),
                    id -> runtime.storage().saveRootValue(file, "panel-message-id", id),
                    msg -> runtime.logger().fine(msg));
        }
        long interval = Math.max(10L, runtime.config().getInt(section + ".live-panel.update-interval", 60));
        panelTask = runtime.scheduleAtFixedRate(this::updatePanel, 10L, interval, TimeUnit.SECONDS);
    }

    private void stopPanel() {
        if (panelTask != null) {
            panelTask.cancel(false);
            panelTask = null;
        }
        if (panel != null) {
            panel.stop();
            panel = null;
        }
    }

    private void updatePanel() {
        if (!active || !runtime.bot().isConnected()) return;
        TextChannel channel = resolveChannel();
        if (channel == null || panel == null) return;
        panel.update(channel, List.of(buildStandingsEmbed().build()));
    }

    private EmbedBuilder buildStandingsEmbed() {
        ModConfig config = runtime.config();
        int topN = Math.max(1, Math.min(MAX_ROWS, config.getInt(section + ".top-n", 5)));
        List<Map.Entry<UUID, Long>> rows = hunt.standings(topN);
        String trophy = config.getString(section + ".trophy-title", defaultTrophy);
        LocalDate start = startDate();
        LocalDate end = endDate();
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(trophy)
                .setColor(eventColor)
                .setTimestamp(Instant.now());
        StringBuilder desc = new StringBuilder();
        if (isActive()) {
            desc.append(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-active"))
                    .replace("%date%", end == null ? "unknown" : end.toString())).append("\n\n");
        } else {
            desc.append(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-upcoming"))
                    .replace("%date%", start == null ? "unknown" : start.toString())
                    .replace("%days%", Long.toString(Math.max(0L, daysUntilStart())))).append("\n\n");
        }
        if (rows.isEmpty()) {
            desc.append(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-empty")));
        } else {
            long max = rows.get(0).getValue();
            String rankTemplate = ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-ranking"));
            for (int i = 0; i < rows.size(); i++) {
                var entry = rows.get(i);
                int filled = max <= 0 ? 0 : (int) Math.round((entry.getValue() / (double) max) * BAR_LENGTH);
                filled = Math.max(0, Math.min(BAR_LENGTH, filled));
                String bar = "`" + "\u2588".repeat(filled) + "\u2591".repeat(BAR_LENGTH - filled) + "`";
                desc.append(rankTemplate
                        .replace("%rank%", Integer.toString(i + 1))
                        .replace("%player%", runtime.resolveName(entry.getKey()))
                        .replace("%points%", Long.toString(entry.getValue())))
                        .append(" ").append(bar).append("\n");
            }
        }
        return embed.setDescription(ModColorUtil.limit(desc.toString(), 3500))
                .setFooter(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-footer")));
    }

    private TextChannel resolveChannel() {
        String custom = runtime.config().getString(section + ".channel", "").trim();
        if (ModColorUtil.isUsableSnowflake(custom)) {
            TextChannel ch = runtime.bot().channelById(custom);
            if (ch != null) return ch;
        }
        return runtime.bot().channel("channels.events");
    }

    private LocalDate startDate() {
        HalloweenEasterEgg current = engine;
        if (current == null) return null;
        LocalDate today = LocalDate.now(zone);
        LocalDate started = current.getWindow().windowStartOn(today);
        return started == null ? current.getWindow().nextStartOnOrAfter(today) : started;
    }

    private LocalDate endDate() {
        HalloweenEasterEgg current = engine;
        LocalDate start = startDate();
        return current == null || start == null ? null : current.getWindow().endIn(start.getYear());
    }

    private long daysUntilStart() {
        HalloweenEasterEgg current = engine;
        return current == null ? -1L : current.isWindowActive() ? 0L : current.daysUntilStart();
    }

    private void payoutRewards(LocalDate windowStart) {
        if (!hunt.claimFinale(windowStart)) return;
        ModConfig config = runtime.config();
        List<Map.Entry<UUID, Long>> all = hunt.standings(Integer.MAX_VALUE);
        if (all.isEmpty()) return;
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) {
            UUID winner = all.get(0).getKey();
            String winnerName = runtime.resolveName(winner);
            for (String cmd : config.getStringList(section + ".rewards.winner")) {
                if (cmd != null && !cmd.isBlank()) {
                    adapter.dispatchConsole(cmd.replace("%player%", winnerName)
                            .replace("%uuid%", winner.toString()));
                }
            }
            for (Map.Entry<UUID, Long> entry : all) {
                String pName = runtime.resolveName(entry.getKey());
                for (String cmd : config.getStringList(section + ".rewards.participant")) {
                    if (cmd != null && !cmd.isBlank()) {
                        adapter.dispatchConsole(cmd.replace("%player%", pName)
                                .replace("%uuid%", entry.getKey().toString()));
                    }
                }
            }
        }
        if (config.getBoolean(section + ".announce-finale", true)) {
            TextChannel channel = resolveChannel();
            if (channel != null) {
                var top = all.get(0);
                channel.sendMessageEmbeds(new EmbedBuilder()
                        .setTitle(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-finale-title")))
                        .setDescription(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-finale"))
                                .replace("%player%", runtime.resolveName(top.getKey()))
                                .replace("%points%", Long.toString(top.getValue())))
                        .setColor(eventColor)
                        .setFooter(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-footer")))
                        .setTimestamp(Instant.now())
                        .build())
                        .queue(ignored -> { }, err -> { });
            }
            if (config.getBoolean(section + ".broadcasts.enabled", true) && runtime.adapter() != null) {
                runtime.adapter().broadcastChat(runtime.messages().get(section + "-in-game-finale"));
            }
        }
    }

    private final class Phases implements HalloweenEasterEgg.PhaseListener {
        @Override
        public void onWindowOpen(LocalDate windowStart) {
            hunt.beginWindow(windowStart);
            active = true;
            startPanel();
            ModConfig config = runtime.config();
            if (config.getBoolean(section + ".announce-open", true)) {
                TextChannel channel = resolveChannel();
                if (channel != null) {
                    LocalDate end = endDate();
                    channel.sendMessageEmbeds(new EmbedBuilder()
                            .setTitle(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-open-title")))
                            .setDescription(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-open"))
                                    .replace("%start%", windowStart.toString())
                                    .replace("%end%", end == null ? "unknown" : end.toString()))
                            .setColor(eventColor)
                            .setFooter(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-footer")))
                            .setTimestamp(Instant.now())
                            .build()).queue(ignored -> { }, err -> { });
                }
                if (config.getBoolean(section + ".broadcasts.enabled", true) && runtime.adapter() != null) {
                    runtime.adapter().broadcastChat(runtime.messages().get(section + "-in-game-open"));
                }
            }
        }

        @Override
        public void onFinale(LocalDate windowStart, LocalDate windowEnd) {
            active = false;
            stopPanel();
            payoutRewards(windowStart);
        }

        @Override
        public void onCountdown(int daysRemaining, LocalDate windowStart) {
            ModConfig config = runtime.config();
            if (!config.getBoolean(section + ".countdown.enabled", true)) return;
            int limit = config.getInt(section + ".countdown.days", 7);
            if (limit <= 0 || daysRemaining > limit) return;
            String markerKey = section + ".countdown." + LocalDate.now(zone);
            if (!runtime.storage().getData(markerKey, "").isEmpty()) return;
            runtime.storage().setData(markerKey, "sent");
            String unit = daysRemaining == 1 ? "day" : "days";
            if (config.getBoolean(section + ".broadcasts.enabled", true) && runtime.adapter() != null) {
                runtime.adapter().broadcastChat(runtime.messages().get(section + "-in-game-countdown",
                        "%days%", Integer.toString(daysRemaining), "%unit%", unit));
            }
            TextChannel channel = resolveChannel();
            if (channel != null) {
                channel.sendMessageEmbeds(new EmbedBuilder()
                        .setTitle(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-countdown-title")))
                        .setDescription(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-countdown"))
                                .replace("%days%", Integer.toString(daysRemaining))
                                .replace("%unit%", unit)
                                .replace("%date%", windowStart.toString()))
                        .setColor(eventColor)
                        .setFooter(ModMessages.stripLegacy(runtime.messages().getRaw(section + "-discord-footer")))
                        .setTimestamp(Instant.now())
                        .build()).queue(ignored -> { }, err -> { });
            }
        }
    }
}
