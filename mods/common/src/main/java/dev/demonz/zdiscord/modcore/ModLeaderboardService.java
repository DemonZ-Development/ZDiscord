package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.PanelMessage;
import dev.demonz.zdiscord.util.HeadUtil;
import dev.demonz.zdiscord.util.PlaytimeTracker;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;

import java.awt.Color;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ModLeaderboardService {

    public static final String BTN_PREV_PREFIX = "zdiscord_lb_prev:";
    public static final String BTN_NEXT_PREFIX = "zdiscord_lb_next:";
    public static final String BTN_REFRESH_PREFIX = "zdiscord_lb_refresh:";
    public static final String STAT_SELECT_ID = "zdiscord_lb_stat_select";

    private static final int BAR_LENGTH = 10;
    private static final String BAR_FILLED = "\u2588";
    private static final String BAR_EMPTY = "\u2591";
    private static final long LIVE_BOARD_MAX_MS = 30L * 60L * 1000L;

    private static final class CachedLeaderboard {
        final long timestamp;
        final List<Map.Entry<UUID, Long>> list;

        CachedLeaderboard(List<Map.Entry<UUID, Long>> list) {
            this.timestamp = System.currentTimeMillis();
            this.list = list;
        }
    }

    private static final class LiveBoard {
        final String channelId;
        final String messageId;
        final long expiresAt;
        volatile String stat;
        volatile int page;

        LiveBoard(String channelId, String messageId, String stat, long expiresAt) {
            this.channelId = channelId;
            this.messageId = messageId;
            this.stat = stat;
            this.expiresAt = expiresAt;
        }
    }

    private final ModRuntime runtime;
    private final Map<UUID, Map<String, Long>> statsCache = new ConcurrentHashMap<>();
    private final Map<String, CachedLeaderboard> sortedCache = new ConcurrentHashMap<>();
    private final Map<String, LiveBoard> liveBoards = new ConcurrentHashMap<>();
    private final PlaytimeTracker playtime = new PlaytimeTracker();
    private PanelMessage panel;
    private ScheduledFuture<?> panelTask;
    private ScheduledFuture<?> liveTask;
    private volatile boolean running;
    private volatile boolean loaded;
    private volatile int perPage = 10;

    public ModLeaderboardService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTasks();
        if (!runtime.config().getBoolean("leaderboard.enabled", true)) {
            running = false;
            return;
        }
        running = true;
        perPage = Math.max(1, Math.min(25, runtime.config().getInt("leaderboard.per-page", 10)));
        if (!loaded) {
            statsCache.clear();
            statsCache.putAll(runtime.storage().loadStats());
            loaded = true;
        }
        sortedCache.clear();
        if (panel == null) {
            panel = new PanelMessage(
                    runtime.storage().loadRootValue("leaderboard_panel.yml", "panel-message-id"),
                    id -> runtime.storage().saveRootValue("leaderboard_panel.yml", "panel-message-id", id),
                    msg -> runtime.logger().fine(msg));
        }
        String channelId = runtime.config().getString("leaderboard.panel-channel", "").trim();
        if (!channelId.isEmpty() && !channelId.startsWith("YOUR_")) {
            long interval = Math.max(2L, runtime.config().getInt("leaderboard.panel-update-interval", 120));
            panelTask = runtime.scheduleAtFixedRate(this::updatePanel, 10L, interval, TimeUnit.SECONDS);
        }
        int refreshSeconds = runtime.config().getInt("leaderboard.auto-refresh-seconds", 60);
        if (refreshSeconds > 0) {
            liveTask = runtime.scheduleAtFixedRate(this::refreshLiveBoards,
                    Math.max(10L, refreshSeconds), Math.max(10L, refreshSeconds), TimeUnit.SECONDS);
        }
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        running = false;
        stopTasks();
        flushAllPlaytime();
        if (panel != null) panel.stop();
        liveBoards.clear();
    }

    private void stopTasks() {
        if (panelTask != null) {
            panelTask.cancel(false);
            panelTask = null;
        }
        if (liveTask != null) {
            liveTask.cancel(false);
            liveTask = null;
        }
    }

    public void onPlayerJoin(UUID playerId) {
        if (playerId != null) playtime.join(playerId, System.currentTimeMillis());
    }

    public void onPlayerQuit(UUID playerId) {
        if (playerId == null) return;
        long seconds = playtime.quit(playerId, System.currentTimeMillis());
        if (seconds > 0) incrementStatBy(playerId, "playtime", seconds);
    }

    public void flushAllPlaytime() {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        long now = System.currentTimeMillis();
        for (ModServerAdapter.OnlinePlayer player : adapter.onlinePlayers()) {
            long seconds = playtime.claim(player.id(), now);
            if (seconds > 0) incrementStatBy(player.id(), "playtime", seconds);
        }
    }

    public void incrementStat(UUID playerId, String stat) {
        incrementStatBy(playerId, stat, 1L);
    }

    public void incrementStatBy(UUID playerId, String stat, long amount) {
        if (playerId == null || amount == 0) return;
        Map<String, Long> map = statsCache.computeIfAbsent(playerId, ignored -> new ConcurrentHashMap<>());
        synchronized (map) {
            long updated = map.getOrDefault(stat, 0L) + amount;
            map.put(stat, updated);
            runtime.storage().saveStat(playerId, stat, updated);
            sortedCache.remove(stat.toLowerCase(Locale.ROOT));
        }
    }

    public long getStat(UUID playerId, String stat) {
        if (playerId == null) return 0L;
        Map<String, Long> map = statsCache.get(playerId);
        return map == null ? 0L : map.getOrDefault(stat, 0L);
    }

    public List<Map.Entry<UUID, Long>> getLeaderboard(String stat, int limit) {
        if (limit <= 0) return List.of();
        String key = stat.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CachedLeaderboard cached = sortedCache.get(key);
        List<Map.Entry<UUID, Long>> list;
        if (cached != null && now - cached.timestamp < 30_000L) {
            list = cached.list;
        } else {
            list = statsCache.entrySet().stream()
                    .filter(e -> e.getValue().containsKey(key))
                    .map(e -> Map.entry(e.getKey(), e.getValue().get(key)))
                    .sorted(Map.Entry.<UUID, Long>comparingByValue().reversed())
                    .toList();
            sortedCache.put(key, new CachedLeaderboard(list));
        }
        return list.stream().limit(limit).toList();
    }

    public void sendLeaderboard(SlashCommandInteractionEvent event, String stat) {
        flushAllPlaytime();
        String key = stat.toLowerCase(Locale.ROOT);
        sortedCache.remove(key);
        EmbedBuilder embed = buildLeaderboardEmbed(key, 0, perPage, event.getUser().getName());
        List<ActionRow> components = buildComponents(key, 0, totalPages(key));
        event.replyEmbeds(embed.build()).addComponents(components).queue(
                hook -> hook.retrieveOriginal().queue(msg -> registerLiveBoard(msg, key)));
    }

    public boolean handleButton(ButtonInteractionEvent event) {
        String id = event.getComponentId();
        if (id.startsWith(BTN_PREV_PREFIX) || id.startsWith(BTN_NEXT_PREFIX)) {
            String[] parts = id.split(":");
            if (parts.length < 3) return false;
            String stat = parts[1];
            int page;
            try {
                page = Integer.parseInt(parts[2]);
            } catch (NumberFormatException invalid) {
                event.reply("This leaderboard control is no longer valid.").setEphemeral(true).queue();
                return true;
            }
            page = Math.max(0, Math.min(page, totalPages(stat) - 1));
            trackLiveBoard(event.getMessage().getId(), stat, page);
            event.editMessageEmbeds(buildLeaderboardEmbed(stat, page, perPage, event.getUser().getName()).build())
                    .setComponents(buildComponents(stat, page, totalPages(stat))).queue();
            return true;
        }
        if (id.startsWith(BTN_REFRESH_PREFIX)) {
            String stat = id.substring(BTN_REFRESH_PREFIX.length());
            flushAllPlaytime();
            sortedCache.remove(stat.toLowerCase(Locale.ROOT));
            trackLiveBoard(event.getMessage().getId(), stat, 0);
            event.editMessageEmbeds(buildLeaderboardEmbed(stat, 0, perPage, event.getUser().getName()).build())
                    .setComponents(buildComponents(stat, 0, totalPages(stat))).queue();
            return true;
        }
        return false;
    }

    public boolean handleSelect(StringSelectInteractionEvent event) {
        if (!STAT_SELECT_ID.equals(event.getComponentId())) return false;
        if (event.getValues().isEmpty()) {
            event.reply("Choose a leaderboard category.").setEphemeral(true).queue();
            return true;
        }
        String stat = event.getValues().get(0);
        trackLiveBoard(event.getMessage().getId(), stat, 0);
        event.editMessageEmbeds(buildLeaderboardEmbed(stat, 0, perPage, event.getUser().getName()).build())
                .setComponents(buildComponents(stat, 0, totalPages(stat))).queue();
        return true;
    }

    private void registerLiveBoard(Message message, String stat) {
        if (runtime.config().getInt("leaderboard.auto-refresh-seconds", 60) <= 0) return;
        liveBoards.put(message.getId(), new LiveBoard(message.getChannel().getId(),
                message.getId(), stat, System.currentTimeMillis() + LIVE_BOARD_MAX_MS));
    }

    private void trackLiveBoard(String messageId, String stat, int page) {
        LiveBoard board = liveBoards.get(messageId);
        if (board != null) {
            board.stat = stat;
            board.page = Math.max(0, page);
        }
    }

    private void refreshLiveBoards() {
        if (!running || !runtime.bot().isConnected() || liveBoards.isEmpty()) return;
        long now = System.currentTimeMillis();
        flushAllPlaytime();
        for (LiveBoard board : List.copyOf(liveBoards.values())) {
            if (now >= board.expiresAt) {
                liveBoards.remove(board.messageId, board);
                continue;
            }
            TextChannel channel = runtime.bot().channelById(board.channelId);
            if (channel == null) {
                liveBoards.remove(board.messageId, board);
                continue;
            }
            String stat = board.stat;
            sortedCache.remove(stat.toLowerCase(Locale.ROOT));
            channel.editMessageEmbedsById(board.messageId,
                    buildLeaderboardEmbed(stat, board.page, perPage, null).build())
                    .setComponents(buildComponents(stat, board.page, totalPages(stat)))
                    .queue(ignored -> { }, err -> liveBoards.remove(board.messageId, board));
        }
    }

    private void updatePanel() {
        if (!running || !runtime.bot().isConnected()) return;
        flushAllPlaytime();
        sortedCache.clear();
        TextChannel channel = runtime.bot().channel("leaderboard.panel-channel");
        if (channel == null) return;
        List<String> stats = runtime.config().getStringList("leaderboard.panel-stats");
        if (stats.isEmpty()) stats = List.of("kills", "deaths", "playtime");
        List<MessageEmbed> embeds = new ArrayList<>();
        for (String stat : stats) {
            embeds.add(buildLeaderboardEmbed(stat.toLowerCase(Locale.ROOT), 0, perPage, null).build());
        }
        embeds.add(buildFollowerEmbed().build());
        if (embeds.size() > 10) embeds = embeds.subList(0, 10);
        panel.update(channel, embeds);
    }

    public EmbedBuilder buildLeaderboardEmbed(String stat, int page, int pageSize, String requesterTag) {
        String key = stat.toLowerCase(Locale.ROOT);
        List<Map.Entry<UUID, Long>> all = getLeaderboard(key, Integer.MAX_VALUE);
        int pages = Math.max(1, (int) Math.ceil(all.size() / (double) pageSize));
        int safePage = Math.max(0, Math.min(page, pages - 1));
        int from = safePage * pageSize;
        int to = Math.min(from + pageSize, all.size());

        EmbedBuilder embed = new EmbedBuilder()
                .setTitle(capitalize(key) + " Leaderboard")
                .setColor(statColor(key))
                .setTimestamp(Instant.now());

        if (all.isEmpty()) {
            return embed.setDescription("No data available for **" + key + "** yet.\n"
                    + "Play on the server to start tracking stats!");
        }
        long maxValue = all.get(0).getValue();
        UUID topId = all.get(0).getKey();
        embed.setThumbnail(runtime.avatarUrl(topId, runtime.resolveName(topId), HeadUtil.SIZE_MEDIUM));

        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to; i++) {
            var entry = all.get(i);
            String name = runtime.resolveName(entry.getKey());
            String value = "playtime".equals(key)
                    ? (entry.getValue() / 3600L) + "h " + ((entry.getValue() % 3600L) / 60L) + "m"
                    : String.valueOf(entry.getValue());
            sb.append("**").append(i + 1).append(".** **").append(name).append("**")
                    .append("  \u2014  `").append(value).append("`\n")
                    .append("\u200b \u200b \u200b \u200b ").append(progressBar(entry.getValue(), maxValue))
                    .append("\n");
        }
        String footer = "Page " + (safePage + 1) + "/" + pages + " \u2022 " + all.size() + " players tracked";
        if (requesterTag != null) footer += " \u2022 " + requesterTag;
        return embed.setDescription(sb.toString()).setFooter(footer + " \u2022 ZDiscord");
    }

    public EmbedBuilder buildFollowerEmbed() {
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Most Followed Players")
                .setColor(ModColorUtil.parseHex("#9B59B6"))
                .setTimestamp(Instant.now());
        List<Map.Entry<UUID, Integer>> ranked = runtime.storage().getTopFollowedPlayers(Integer.MAX_VALUE);
        if (ranked.isEmpty()) {
            return embed.setDescription("No players have followers yet.\n"
                    + "Use `/profile` and hit the **Follow** button!");
        }
        int limit = Math.min(10, ranked.size());
        int maxVal = ranked.get(0).getValue();
        UUID topId = ranked.get(0).getKey();
        embed.setThumbnail(runtime.avatarUrl(topId, runtime.resolveName(topId), HeadUtil.SIZE_MEDIUM));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            var entry = ranked.get(i);
            sb.append("**").append(i + 1).append(".** **").append(runtime.resolveName(entry.getKey())).append("**")
                    .append("  \u2014  `").append(entry.getValue()).append(" followers`\n")
                    .append("\u200b \u200b \u200b \u200b ").append(progressBar(entry.getValue(), maxVal))
                    .append("\n");
        }
        return embed.setDescription(sb.toString())
                .setFooter(ranked.size() + " players with followers \u2022 ZDiscord");
    }

    private List<ActionRow> buildComponents(String stat, int page, int pages) {
        return List.of(
                ActionRow.of(
                        Button.secondary(BTN_PREV_PREFIX + stat + ":" + (page - 1), "Previous")
                                .withDisabled(page <= 0),
                        Button.primary(BTN_REFRESH_PREFIX + stat, "Refresh"),
                        Button.secondary(BTN_NEXT_PREFIX + stat + ":" + (page + 1), "Next")
                                .withDisabled(page >= pages - 1)),
                ActionRow.of(StringSelectMenu.create(STAT_SELECT_ID)
                        .setPlaceholder("Switch stat category")
                        .setMinValues(1)
                        .setMaxValues(1)
                        .addOption("Kills", "kills", "Player vs player kills")
                        .addOption("Deaths", "deaths", "Total player deaths")
                        .addOption("Playtime", "playtime", "Total time played")
                        .build()));
    }

    private int totalPages(String stat) {
        return Math.max(1, (int) Math.ceil(getLeaderboard(stat, Integer.MAX_VALUE).size() / (double) perPage));
    }

    private static String progressBar(long value, long max) {
        if (max <= 0) return "`" + BAR_EMPTY.repeat(BAR_LENGTH) + "`";
        int filled = Math.max(0, Math.min(BAR_LENGTH, (int) Math.round((value / (double) max) * BAR_LENGTH)));
        return "`" + BAR_FILLED.repeat(filled) + BAR_EMPTY.repeat(BAR_LENGTH - filled) + "`";
    }

    private static Color statColor(String stat) {
        return switch (stat) {
            case "kills" -> new Color(0xE74C3C);
            case "deaths" -> new Color(0x95A5A6);
            case "playtime" -> new Color(0x3498DB);
            case "followers" -> new Color(0x9B59B6);
            default -> new Color(0xF1C40F);
        };
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
