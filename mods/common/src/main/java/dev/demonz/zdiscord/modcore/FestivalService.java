package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.util.FestivalCalendar;
import dev.demonz.zdiscord.util.FestivalCalendar.Festival;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class FestivalService {

    public enum State {
        UPCOMING,
        COUNTDOWN,
        FESTIVAL_DAY
    }

    public record Status(Festival festival, LocalDate date, long daysUntil, State state) {
    }

    private static final Pattern SNOWFLAKE = Pattern.compile("\\d{17,20}");

    private final ModRuntime runtime;
    private final Set<String> greeted = ConcurrentHashMap.newKeySet();
    private final Set<String> previouslyActive = ConcurrentHashMap.newKeySet();
    private volatile List<Festival> festivals = FestivalCalendar.defaults();
    private volatile ZoneId zone = ZoneId.systemDefault();
    private volatile int countdownDays = 30;

    public FestivalService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void loadSettings() {
        ModConfig config = runtime.config();
        festivals = FestivalCalendar.parse(config.getMapList("festivals.events"),
                warning -> runtime.logger().warning(warning));
        String timezone = config.getString("festivals.timezone", "server").trim();
        try {
            zone = timezone.isEmpty() || timezone.equalsIgnoreCase("server")
                    ? ZoneId.systemDefault() : ZoneId.of(timezone);
        } catch (DateTimeException failure) {
            zone = ZoneId.systemDefault();
            runtime.logger().warning("Invalid festivals timezone; using server timezone.");
        }
        countdownDays = Math.max(0, config.getInt("festivals.countdown-days", 30));
    }

    public void checkNow() {
        if (!runtime.isRunning()) return;
        if (!runtime.config().getBoolean("festivals.enabled", true)) return;
        LocalDate today = LocalDate.now(zone);
        for (Festival festival : festivals) {
            long days = festival.daysUntil(today);
            LocalDate date = festival.nextOnOrAfter(today);
            String activeKey = festival.id() + "@" + date;
            if (days == 0) {
                previouslyActive.add(activeKey);
                sendWishOnce(festival, today);
                deliverPendingWishes();
            } else if (days > 0 && days <= countdownDays) {
                previouslyActive.add(activeKey);
                announceCountdown(festival, today, date, days);
            } else if (previouslyActive.remove(activeKey)) {
                runtime.logger().info("[Festivals] " + festival.name()
                        + " window has ended; countdown deactivated.");
            }
        }
    }

    private void announceCountdown(Festival festival, LocalDate today, LocalDate date, long days) {
        String markerKey = "festivals.countdown." + festival.id();
        String marker = today + "@" + date;
        if (marker.equals(runtime.storage().getData(markerKey, ""))) return;
        runtime.storage().setData(markerKey, marker);
        String unit = days == 1 ? "day" : "days";
        runtime.logger().info("[Festivals] " + festival.name()
                + " in " + days + " " + unit + " (" + date + ").");
    }

    private void sendWishOnce(Festival festival, LocalDate today) {
        String markerKey = "festivals.wish." + festival.id();
        String marker = today.toString();
        if (marker.equals(runtime.storage().getData(markerKey, ""))) return;
        runtime.storage().setData(markerKey, marker);
        String wish = festival.wish().isBlank() ? "Happy " + festival.name() + "!" : festival.wish();
        runtime.logger().info("[Festivals] " + festival.name() + ": " + wish);
        sendDiscordWishOnce(festival, today, wish);
        sendToAdmins(festival, today, wish, null);
    }

    public void deliverPendingWishes() {
        if (!runtime.isRunning()) return;
        LocalDate today = LocalDate.now(zone);
        for (Festival festival : festivals) {
            if (!festival.isToday(today)) continue;
            if (!today.toString().equals(runtime.storage().getData(
                    "festivals.wish." + festival.id(), ""))) continue;
            String wish = festival.wish().isBlank() ? "Happy " + festival.name() + "!" : festival.wish();
            sendDiscordWishOnce(festival, today, wish);
        }
    }

    private void sendDiscordWishOnce(Festival festival, LocalDate today, String wish) {
        String markerKey = "festivals.wish-discord." + festival.id();
        if (today.toString().equals(runtime.storage().getData(markerKey, ""))) return;
        String adminChannel = resolveAdminChannelId();
        if (adminChannel == null) return;
        String discordWish = ModMessages.stripLegacy(runtime.messages().get("festival-discord-wish",
                "%festival%", festival.name(), "%wish%", wish, "%date%", today.toString()));
        if (runtime.bot().sendPlainToChannelId(adminChannel,
                discordWish.isBlank() ? festival.name() + ": " + wish : discordWish)) {
            runtime.storage().setData(markerKey, today.toString());
        }
    }

    public void greetOnJoin(UUID playerId) {
        if (!runtime.isRunning() || playerId == null) return;
        if (!runtime.config().getBoolean("festivals.enabled", true)) return;
        LocalDate today = LocalDate.now(zone);
        for (Festival festival : festivals) {
            if (!festival.isToday(today)) continue;
            String wish = festival.wish().isBlank() ? "Happy " + festival.name() + "!" : festival.wish();
            sendToAdmins(festival, today, wish, playerId);
            return;
        }
    }

    private void sendToAdmins(Festival festival, LocalDate today, String wish, UUID onlyPlayer) {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter == null) return;
        String message = runtime.messages().get("festival-in-game-wish",
                "%festival%", festival.name(), "%wish%", wish, "%date%", today.toString());
        List<ModServerAdapter.OnlinePlayer> targets = new ArrayList<>();
        if (onlyPlayer != null) {
            adapter.playerName(onlyPlayer).ifPresent(name ->
                    targets.add(new ModServerAdapter.OnlinePlayer(onlyPlayer, name)));
        } else {
            targets.addAll(adapter.onlinePlayers());
        }
        for (ModServerAdapter.OnlinePlayer player : targets) {
            if (!adapter.isAdmin(player.id())) continue;
            String key = festival.id() + "@" + today + ":" + player.id();
            if (!greeted.add(key)) continue;
            adapter.sendToPlayer(player.id(), message);
        }
    }

    private String resolveAdminChannelId() {
        ModConfig config = runtime.config();
        String configured = config.getString("festivals.admin-channel", "").trim();
        if (isUsable(configured)) return configured;
        String admin = config.getString("channels.admin", "").trim();
        if (isUsable(admin)) return admin;
        String staff = config.getString("staff-chat.channel", "").trim();
        return isUsable(staff) ? staff : null;
    }

    private boolean isUsable(String value) {
        return value != null && !value.isBlank() && !value.startsWith("YOUR_")
                && SNOWFLAKE.matcher(value).matches();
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
        String normalized = id.trim().toLowerCase(java.util.Locale.ROOT);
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
}
