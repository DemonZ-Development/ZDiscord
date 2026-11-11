package dev.demonz.zdiscord.modules;

import dev.demonz.zdiscord.ZDiscord;
import dev.demonz.zdiscord.platform.PlatformAdapter;
import dev.demonz.zdiscord.util.ColorUtil;
import dev.demonz.zdiscord.util.FestivalCalendar;
import dev.demonz.zdiscord.util.FestivalCalendar.Festival;
import dev.demonz.zdiscord.util.ZLogger;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class FestivalModule {

    public enum State {
        UPCOMING,
        COUNTDOWN,
        FESTIVAL_DAY
    }

    public record Status(Festival festival, LocalDate date, long daysUntil, State state) {
    }

    private static final long CHECK_PERIOD_TICKS = 1200L * 30L;

    private final ZDiscord plugin;
    private final Set<String> greeted = ConcurrentHashMap.newKeySet();
    private final Set<String> previouslyActive = ConcurrentHashMap.newKeySet();
    private volatile boolean running;
    private volatile List<Festival> festivals = FestivalCalendar.defaults();
    private volatile ZoneId zone = ZoneId.systemDefault();
    private volatile int countdownDays = 30;
    private volatile String adminChannel = "";
    private volatile String adminPermission = "zdiscord.admin";
    private PlatformAdapter.TaskHandle timer;

    public FestivalModule(ZDiscord plugin) {
        this.plugin = plugin;
    }

    public synchronized void init() {
        loadSettings();
        running = true;
        restartTimer();
        checkNow(true);
        ZLogger.info(ZLogger.Category.EVENTS, "Festivals enabled ("
                + festivals.size() + " festival" + (festivals.size() == 1 ? "" : "s")
                + ", countdown window " + countdownDays + " days, " + zone + ").");
    }

    public synchronized void reload() {
        if (!running) {
            init();
            return;
        }
        loadSettings();
        restartTimer();
        checkNow(true);
    }

    public synchronized void shutdown() {
        running = false;
        cancelTimer();
        greeted.clear();
        previouslyActive.clear();
    }

    private void loadSettings() {
        FileConfiguration config = plugin.getConfigManager().getConfig();
        festivals = FestivalCalendar.parse(config.getMapList("festivals.events"),
                warning -> ZLogger.warn(ZLogger.Category.EVENTS, warning));
        String timezone = config.getString("festivals.timezone", "server").trim();
        try {
            zone = timezone.isEmpty() || timezone.equalsIgnoreCase("server")
                    ? ZoneId.systemDefault() : ZoneId.of(timezone);
        } catch (DateTimeException failure) {
            zone = ZoneId.systemDefault();
            ZLogger.warn(ZLogger.Category.EVENTS, "Invalid festivals timezone; using server timezone.");
        }
        countdownDays = Math.max(0, config.getInt("festivals.countdown-days", 30));
        adminChannel = config.getString("festivals.admin-channel", "").trim();
        String permission = config.getString("festivals.admin-permission", "zdiscord.admin").trim();
        adminPermission = permission.isEmpty() ? "zdiscord.admin" : permission;
    }

    private synchronized void restartTimer() {
        cancelTimer();
        if (!running) return;
        timer = plugin.getPlatformAdapter().scheduleAsyncTimer(() -> checkNow(false),
                CHECK_PERIOD_TICKS, CHECK_PERIOD_TICKS);
    }

    private synchronized void cancelTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
    }

    public void checkNow(boolean startup) {
        if (!running) return;
        LocalDate today = LocalDate.now(zone);
        for (Festival festival : festivals) {
            if (!running) return;
            long days = festival.daysUntil(today);
            LocalDate date = festival.nextOnOrAfter(today);
            String activeKey = festival.id() + "@" + date;
            if (days == 0) {
                previouslyActive.add(activeKey);
                announceCountdown(festival, today, date, 0L);
                sendWishOnce(festival, today);
                deliverPendingDiscordWishes(today);
            } else if (days > 0 && days <= countdownDays) {
                previouslyActive.add(activeKey);
                announceCountdown(festival, today, date, days);
            } else if (previouslyActive.remove(activeKey)) {
                ZLogger.info(ZLogger.Category.EVENTS,
                        "[Festivals] " + festival.name() + " window has ended; countdown deactivated.");
            }
        }
    }

    private void announceCountdown(Festival festival, LocalDate today, LocalDate date, long days) {
        if (days <= 0) return;
        String markerKey = "festivals.countdown." + festival.id();
        String marker = today + "@" + date;
        String stored = plugin.getStorageManager() == null
                ? "" : plugin.getStorageManager().getData(markerKey, "");
        if (marker.equals(stored)) return;
        if (plugin.getStorageManager() != null) plugin.getStorageManager().setData(markerKey, marker);
        String unit = days == 1 ? "day" : "days";
        ZLogger.info(ZLogger.Category.EVENTS, "[Festivals] " + festival.name()
                + " in " + days + " " + unit + " (" + date + ").");
    }

    private void sendWishOnce(Festival festival, LocalDate today) {
        String markerKey = "festivals.wish." + festival.id();
        String marker = today.toString();
        String stored = plugin.getStorageManager() == null
                ? "" : plugin.getStorageManager().getData(markerKey, "");
        if (marker.equals(stored)) return;
        if (plugin.getStorageManager() != null) plugin.getStorageManager().setData(markerKey, marker);
        String wish = festival.wish().isBlank() ? defaultWish(festival) : festival.wish();
        ZLogger.info(ZLogger.Category.EVENTS, "[Festivals] " + festival.name() + ": " + wish);
        sendDiscordWishOnce(festival, today, wish);
        sendAdminInGameWish(festival, today, wish, null);
    }

    private void deliverPendingDiscordWishes(LocalDate today) {
        for (Festival festival : festivals) {
            if (!festival.isToday(today)) continue;
            String wishMarker = plugin.getStorageManager() == null
                    ? "" : plugin.getStorageManager().getData("festivals.wish." + festival.id(), "");
            if (!today.toString().equals(wishMarker)) continue;
            String wish = festival.wish().isBlank() ? defaultWish(festival) : festival.wish();
            sendDiscordWishOnce(festival, today, wish);
        }
    }

    private void sendDiscordWishOnce(Festival festival, LocalDate today, String wish) {
        String markerKey = "festivals.wish-discord." + festival.id();
        String stored = plugin.getStorageManager() == null
                ? "" : plugin.getStorageManager().getData(markerKey, "");
        if (today.toString().equals(stored)) return;
        TextChannel channel = resolveAdminChannel();
        if (channel == null) return;
        if (plugin.getStorageManager() != null) {
            plugin.getStorageManager().setData(markerKey, today.toString());
        }
        sendAdminDiscordWish(festival, today, wish, channel);
    }

    public void greetPlayer(Player player) {
        if (!running || player == null) return;
        LocalDate today = LocalDate.now(zone);
        for (Festival festival : festivals) {
            if (!festival.isToday(today)) continue;
            String wish = festival.wish().isBlank() ? defaultWish(festival) : festival.wish();
            sendAdminInGameWish(festival, today, wish, player);
            return;
        }
    }

    private void sendAdminInGameWish(Festival festival, LocalDate today, String wish, Player onlyPlayer) {
        String message = inGameWish(festival, today, wish);
        Consumer<Player> deliver = player -> {
            if (player == null || !player.isOnline()) return;
            if (!isAdmin(player)) return;
            String key = festival.id() + "@" + today + ":" + player.getUniqueId();
            if (!greeted.add(key)) return;
            plugin.getPlatformAdapter().runForEntity(player, () -> {
                if (player.isOnline()) player.sendMessage(message);
            });
        };
        try {
            if (onlyPlayer != null) {
                deliver.accept(onlyPlayer);
            } else {
                for (Player player : Bukkit.getOnlinePlayers()) deliver.accept(player);
            }
        } catch (RuntimeException failure) {
            ZLogger.debug(ZLogger.Category.EVENTS,
                    "Could not deliver festival wish in-game: " + failure.getMessage());
        }
    }

    private void sendAdminDiscordWish(Festival festival, LocalDate today, String wish, TextChannel channel) {
        if (channel == null) return;
        String message = ColorUtil.stripColor(plugin.getMessageManager().get("festival-discord-wish",
                "%festival%", festival.name(), "%wish%", wish, "%date%", today.toString()));
        if (message.isBlank()) {
            message = festival.name() + ": " + wish;
        }
        try {
            channel.sendMessage(message).setAllowedMentions(java.util.Collections.emptyList())
                    .queue(ignored -> { },
                            failure -> ZLogger.debug(ZLogger.Category.EVENTS,
                                    "Could not send festival wish to admin channel: " + failure.getMessage()));
        } catch (RuntimeException failure) {
            ZLogger.debug(ZLogger.Category.EVENTS,
                    "Could not send festival wish to admin channel: " + failure.getMessage());
        }
    }

    private TextChannel resolveAdminChannel() {
        if (plugin.getBotManager() == null || !plugin.getBotManager().isConnected()) return null;
        if (isUsableChannelId(adminChannel)) {
            TextChannel channel = plugin.getBotManager().getTextChannel("festivals.admin-channel");
            if (channel != null) return channel;
        }
        String admin = plugin.getConfigManager().getString("channels.admin", "").trim();
        if (isUsableChannelId(admin)) {
            TextChannel channel = plugin.getBotManager().getTextChannel("channels.admin");
            if (channel != null) return channel;
        }
        String staffChannel = plugin.getConfigManager().getString("staff-chat.channel", "").trim();
        if (isUsableChannelId(staffChannel)) {
            return plugin.getBotManager().getTextChannel("staff-chat.channel");
        }
        return null;
    }

    private boolean isUsableChannelId(String value) {
        return value != null && !value.isBlank() && !value.startsWith("YOUR_")
                && TicketModule.isUsableSnowflake(value);
    }

    private boolean isAdmin(Player player) {
        try {
            return player.hasPermission(adminPermission);
        } catch (RuntimeException failure) {
            return player.isOp();
        }
    }

    private String inGameWish(Festival festival, LocalDate today, String wish) {
        String configured = plugin.getMessageManager().get("festival-in-game-wish",
                "%festival%", festival.name(), "%wish%", wish, "%date%", today.toString());
        if (configured != null && !configured.isBlank()) return configured;
        return festival.name() + ": " + wish;
    }

    private String defaultWish(Festival festival) {
        return "Happy " + festival.name() + "!";
    }

    public List<Status> statuses() {
        return statuses(LocalDate.now(zone));
    }

    public List<Status> statuses(LocalDate today) {
        List<Status> result = new ArrayList<>();
        for (Festival festival : festivals) {
            long days = festival.daysUntil(today);
            State state = days == 0 ? State.FESTIVAL_DAY
                    : days > 0 && days <= countdownDays ? State.COUNTDOWN : State.UPCOMING;
            result.add(new Status(festival, festival.nextOnOrAfter(today), days, state));
        }
        result.sort(Comparator.comparingLong(Status::daysUntil));
        return List.copyOf(result);
    }

    public Status nextStatus() {
        List<Status> all = statuses();
        return all.isEmpty() ? null : all.get(0);
    }

    public Status statusFor(String id) {
        if (id == null) return null;
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (Status status : statuses()) {
            if (status.festival().id().equals(normalized)
                    || status.festival().name().equalsIgnoreCase(normalized)) {
                return status;
            }
        }
        return null;
    }

    public List<Festival> festivals() {
        return festivals;
    }

    public int countdownDays() {
        return countdownDays;
    }

    public boolean isRunning() {
        return running;
    }

    public ZoneId zone() {
        return zone;
    }

    public Set<UUID> greetedPlayers() {
        Set<UUID> result = new HashSet<>();
        for (String key : greeted) {
            int separator = key.lastIndexOf(':');
            if (separator < 0) continue;
            try {
                result.add(UUID.fromString(key.substring(separator + 1)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }
}
