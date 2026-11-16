package dev.demonz.zdiscord.minecraft.commands;

import dev.demonz.zdiscord.ZDiscord;
import dev.demonz.zdiscord.util.SkinUtil;
import dev.demonz.zdiscord.util.UpdateChecker;
import dev.demonz.zdiscord.util.ZLogger;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("deprecation")
public class ZDiscordCommand implements CommandExecutor, TabCompleter {

    private final ZDiscord plugin;
    private final Set<UUID> dismissedUpdates = ConcurrentHashMap.newKeySet();

    public ZDiscordCommand(ZDiscord plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> handleReload(sender);
            case "status" -> handleStatus(sender);
            case "link" -> handleLink(sender);
            case "embed" -> handleEmbed(sender, args);
            case "ticket" -> handleTicket(sender, args);
            case "unlink" -> handleUnlink(sender, args);
            case "halloween" -> handleHalloween(sender, args);
            case "winter" -> handleWinter(sender, args);
            case "roles" -> handleRoles(sender, args);
            case "festivals" -> handleFestivals(sender, args);
            case "panel" -> handlePanel(sender);
            case "lockdown" -> handleLockdown(sender);
            case "update" -> handleUpdate(sender, args);
            case "dump" -> handleDump(sender);
            case "diagnostics" -> handleDiagnostics(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("");
        sender.sendMessage("ZDiscord commands:");
        if (sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage("  /zdiscord reload");
            sender.sendMessage("  /zdiscord status");
            sender.sendMessage("  /zdiscord diagnostics");
        }
        if (sender.hasPermission("zdiscord.link")) {
            sender.sendMessage("  /zdiscord link");
            sender.sendMessage("  /zdiscord unlink [player]");
        }
        if (sender.hasPermission("zdiscord.embed")) {
            sender.sendMessage("  /zdiscord embed <title> <description>");
        }
        if (sender.hasPermission("zdiscord.ticket")) {
            sender.sendMessage("  /zdiscord ticket <subject>");
        }
        if (sender.hasPermission("zdiscord.halloween")) {
            sender.sendMessage("  /zdiscord halloween [status|top]");
        }
        if (sender.hasPermission("zdiscord.winter")) {
            sender.sendMessage("  /zdiscord winter [status|top]");
        }
        if (sender.hasPermission("zdiscord.festivals")) {
            sender.sendMessage("  /zdiscord festivals [status|<festival>]");
        }
        if (sender.hasPermission("zdiscord.roles")) {
            sender.sendMessage("  /zdiscord roles [status|list|sync [player]]");
        }
        if (sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage("  /zdiscord panel");
            sender.sendMessage("  /zdiscord lockdown");
            sender.sendMessage("  /zdiscord update [check|dismiss]");
            sender.sendMessage("  /zdiscord dump");
        }
        sender.sendMessage("");
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        plugin.reload();
        sender.sendMessage(plugin.getMessageManager().get("reload-success"));
    }

    private void handleStatus(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }

        var botManager = plugin.getBotManager();
        boolean connected = botManager != null && botManager.isConnected();

        sender.sendMessage("");
        sender.sendMessage("ZDiscord status");
        sender.sendMessage("  Discord bot: " + (connected ? "Online" : "Offline"));
        if (connected) {
            var jda = botManager.getJda();
            if (jda != null) {
                long ping = jda.getGatewayPing();
                String pingLabel = ping < 100 ? "good" : ping < 250 ? "elevated" : "high";
                sender.sendMessage("  Bot name: " + jda.getSelfUser().getName());
                sender.sendMessage("  Gateway ping: " + ping + "ms (" + pingLabel + ")");
                sender.sendMessage("  Guilds: " + jda.getGuilds().size());
            }
        }
        sender.sendMessage("  Platform: " + plugin.getPlatformAdapter().getPlatformName());
        var server = plugin.getServerPlatform();
        if (server != null) {
            sender.sendMessage("  Server: " + server.software() + " " + server.minecraftVersion()
                    + " | Java " + server.javaMajor()
                    + " | Loaders: " + server.loaderSummary()
                    + (server.hybrid() ? " (hybrid)" : ""));
            if (!server.loadedMods().isEmpty()) {
                sender.sendMessage("  Loaded mods: " + server.loadedMods().size());
            }
            var festivals = plugin.getFestivalModule();
            if (festivals != null) {
                var next = festivals.nextStatus();
                if (next != null) {
                    sender.sendMessage("  Next festival: " + next.festival().name()
                            + " on " + next.date() + " (" + next.daysUntil() + "d)");
                }
            }
        }
        sender.sendMessage("  Version: v" + plugin.getDescription().getVersion());
        sender.sendMessage("");
    }

    private void handleLink(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getMessageManager().get("player-only"));
            return;
        }
        if (!sender.hasPermission("zdiscord.link")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (plugin.getLinkModule() == null) {
            sender.sendMessage("Account linking is disabled in config.yml.");
            return;
        }

        String code = plugin.getLinkModule().generateCode(player);
        if (code == null) return;
        sender.sendMessage(plugin.getMessageManager().get("link-code-generated", "%code%", code));
    }

    private void handleEmbed(CommandSender sender, String[] args) {
        if (!sender.hasPermission("zdiscord.embed")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (plugin.getEmbedBuilderModule() == null) {
            sender.sendMessage("The Discord bot is not connected.");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("Usage: /zdiscord embed <title> <description>");
            return;
        }
        plugin.getEmbedBuilderModule().createAndSend(sender,
                args[1], String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
    }

    private void handleTicket(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getMessageManager().get("player-only"));
            return;
        }
        if (!sender.hasPermission("zdiscord.ticket")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (plugin.getTicketModule() == null) {
            sender.sendMessage("The ticket system is disabled in config.yml.");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage("Usage: /zdiscord ticket <subject>");
            return;
        }
        plugin.getTicketModule().createTicketFromMC(player,
                String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
    }

    private void handleUnlink(CommandSender sender, String[] args) {
        if (args.length > 2) {
            sender.sendMessage("Usage: /zdiscord unlink [player]");
            return;
        }
        var links = plugin.getLinkModule();
        if (links == null) {
            sender.sendMessage("Account linking is disabled in config.yml.");
            return;
        }
        if (args.length == 2) {
            if (!sender.hasPermission("zdiscord.admin")) {
                sender.sendMessage(plugin.getMessageManager().get("no-permission"));
                return;
            }
            var target = plugin.getServer().getOfflinePlayer(args[1]);
            if (!links.isLinked(target.getUniqueId())) {
                sender.sendMessage(args[1] + " is not linked to a Discord account.");
                return;
            }
            links.unlink(target.getUniqueId());
            sender.sendMessage("Unlinked " + args[1] + " from Discord.");
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getMessageManager().get("player-only"));
            return;
        }
        if (!sender.hasPermission("zdiscord.link")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (!links.isLinked(player.getUniqueId())) {
            sender.sendMessage("Your account is not linked to Discord.");
            return;
        }
        links.unlink(player.getUniqueId());
        sender.sendMessage("Your account has been unlinked from Discord.");
    }

    private void handleWinter(CommandSender sender, String[] args) {
        var messages = plugin.getMessageManager();
        if (!sender.hasPermission("zdiscord.winter")) {
            sender.sendMessage(messages.get("no-permission"));
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "status";
        if (args.length > 2 || !(action.equals("status") || action.equals("top"))) {
            sender.sendMessage(messages.get("winter-usage"));
            return;
        }

        var winter = plugin.getWinterModule();
        if (winter == null) {
            sender.sendMessage(messages.get("winter-disabled"));
            return;
        }

        if (action.equals("top")) {
            int limit = Math.max(1, Math.min(25, plugin.getConfigManager().getInt("winter.top-n", 5)));
            var standings = winter.standings(limit);
            sender.sendMessage(messages.get("winter-top-header"));
            if (standings.isEmpty()) {
                sender.sendMessage(messages.get("winter-empty"));
                return;
            }
            for (int index = 0; index < standings.size(); index++) {
                var row = standings.get(index);
                sender.sendMessage(messages.get("winter-top-entry",
                        "%rank%", Integer.toString(index + 1),
                        "%player%", winter.displayName(row.getKey()),
                        "%points%", Long.toString(row.getValue())));
            }
            return;
        }

        boolean active = winter.isActive();
        var date = active ? winter.endDate() : winter.startDate();
        sender.sendMessage(messages.get("winter-status",
                "%state%", messages.get(active ? "winter-state-active" : "winter-state-upcoming"),
                "%date%", date == null ? "unknown" : date.toString()));
        if (sender instanceof Player player) {
            sender.sendMessage(messages.get("winter-score", "%points%",
                    Long.toString(winter.score(player.getUniqueId()))));
        }
    }

    private void handleHalloween(CommandSender sender, String[] args) {
        var messages = plugin.getMessageManager();
        if (!sender.hasPermission("zdiscord.halloween")) {
            sender.sendMessage(messages.get("no-permission"));
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "status";
        if (args.length > 2 || !(action.equals("status") || action.equals("top"))) {
            sender.sendMessage(messages.get("halloween-usage"));
            return;
        }

        var halloween = plugin.getHalloweenModule();
        if (halloween == null) {
            sender.sendMessage(messages.get("halloween-disabled"));
            return;
        }

        if (action.equals("top")) {
            int limit = Math.max(1, Math.min(25, plugin.getConfigManager().getInt("halloween.top-n", 5)));
            var standings = halloween.standings(limit);
            sender.sendMessage(messages.get("halloween-top-header"));
            if (standings.isEmpty()) {
                sender.sendMessage(messages.get("halloween-empty"));
                return;
            }
            for (int index = 0; index < standings.size(); index++) {
                var row = standings.get(index);
                sender.sendMessage(messages.get("halloween-top-entry",
                        "%rank%", Integer.toString(index + 1),
                        "%player%", halloween.displayName(row.getKey()),
                        "%points%", Long.toString(row.getValue())));
            }
            return;
        }

        boolean active = halloween.isActive();
        var date = active ? halloween.endDate() : halloween.startDate();
        sender.sendMessage(messages.get("halloween-status",
                "%state%", messages.get(active ? "halloween-state-active" : "halloween-state-upcoming"),
                "%date%", date == null ? "unknown" : date.toString()));
        if (sender instanceof Player player) {
            sender.sendMessage(messages.get("halloween-score", "%points%",
                    Long.toString(halloween.score(player.getUniqueId()))));
        }
    }

    private void handleRoles(CommandSender sender, String[] args) {
        var messages = plugin.getMessageManager();
        if (!sender.hasPermission("zdiscord.roles")) {
            sender.sendMessage(messages.get("no-permission"));
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "status";
        var roles = plugin.getRoleSyncModule();
        if (roles == null) {
            sender.sendMessage(messages.get("role-sync-disabled"));
            return;
        }
        switch (action) {
            case "status" -> {
                if (args.length > 2) {
                    sender.sendMessage(messages.get("role-sync-usage"));
                    return;
                }
                sender.sendMessage(messages.get("role-sync-status",
                        "%mappings%", Integer.toString(roles.mappingCount()),
                        "%luckperms%", roles.isLuckPermsAvailable() ? "installed" : "missing",
                        "%interval%", Integer.toString(roles.syncIntervalSeconds())));
                if (!roles.isLuckPermsAvailable()) {
                    sender.sendMessage(messages.get("role-sync-luckperms-missing"));
                }
            }
            case "list" -> {
                if (args.length > 2) {
                    sender.sendMessage(messages.get("role-sync-usage"));
                    return;
                }
                if (roles.mappings().isEmpty()) {
                    sender.sendMessage(messages.get("role-sync-empty"));
                    return;
                }
                for (var mapping : roles.mappings()) {
                    sender.sendMessage(messages.get("role-sync-entry",
                            "%role%", mapping.discordRoleId(),
                            "%group%", mapping.luckyPermsGroup(),
                            "%direction%", mapping.direction().name().toLowerCase(Locale.ROOT)));
                }
            }
            case "sync" -> {
                if (args.length > 3) {
                    sender.sendMessage(messages.get("role-sync-usage"));
                    return;
                }
                if (args.length == 3) {
                    var links = plugin.getLinkModule();
                    var target = plugin.getServer().getOfflinePlayer(args[2]);
                    if (links == null || !links.isLinked(target.getUniqueId())) {
                        sender.sendMessage(messages.get("role-sync-no-linked", "%player%", args[2]));
                        return;
                    }
                    boolean queued = roles.requestSync(target.getUniqueId());
                    sender.sendMessage(queued
                            ? messages.get("role-sync-synced", "%player%", args[2])
                            : messages.get("role-sync-no-linked", "%player%", args[2]));
                    return;
                }
                int count = roles.syncOnline();
                sender.sendMessage(messages.get("role-sync-syncing-online",
                        "%count%", Integer.toString(count)));
            }
            default -> sender.sendMessage(messages.get("role-sync-usage"));
        }
    }

    private void handleFestivals(CommandSender sender, String[] args) {
        var messages = plugin.getMessageManager();
        if (!sender.hasPermission("zdiscord.festivals")) {
            sender.sendMessage(messages.get("no-permission"));
            return;
        }
        var festivals = plugin.getFestivalModule();
        if (festivals == null) {
            sender.sendMessage(messages.get("festival-disabled"));
            return;
        }
        if (args.length > 2) {
            sender.sendMessage(messages.get("festival-usage"));
            return;
        }
        if (args.length == 2 && !"status".equalsIgnoreCase(args[1])) {
            var single = festivals.statusFor(args[1]);
            if (single == null) {
                sender.sendMessage(messages.get("festival-usage"));
                return;
            }
            sender.sendMessage(festivalEntry(single));
            return;
        }
        var statuses = festivals.statuses();
        if (statuses.isEmpty()) {
            sender.sendMessage(messages.get("festival-disabled"));
            return;
        }
        var next = statuses.get(0);
        sender.sendMessage(messages.get("festival-status",
                "%festival%", next.festival().name(),
                "%date%", next.date() == null ? "unknown" : next.date().toString(),
                "%days%", Long.toString(next.daysUntil()),
                "%unit%", next.daysUntil() == 1 ? "day" : "days"));
        for (var status : statuses) {
            sender.sendMessage(festivalEntry(status));
        }
    }

    private String festivalEntry(dev.demonz.zdiscord.modules.FestivalModule.Status status) {
        var messages = plugin.getMessageManager();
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

    private void handlePanel(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (plugin.getTicketModule() == null) {
            sender.sendMessage("The ticket system is disabled in config.yml.");
            return;
        }
        if (plugin.getBotManager() == null || !plugin.getBotManager().isConnected()) {
            sender.sendMessage("The Discord bot is not connected.");
            return;
        }

        String panelChannelId = plugin.getConfigManager().getString("tickets.panel-channel", "");
        if (panelChannelId.isEmpty()) {
            panelChannelId = plugin.getConfigManager().getString("channels.ticket-category", "");
        }
        if (panelChannelId.isEmpty()) {
            sender.sendMessage("Set tickets.panel-channel in config.yml first, "
                    + "or run /setup in Discord to configure tickets.");
            return;
        }

        final String targetChannelId = panelChannelId;
        plugin.getPlatformAdapter().runAsync(() -> {
            try {
                var channel = plugin.getBotManager().getJda().getTextChannelById(targetChannelId);
                if (channel == null) {
                    reply(sender, "Channel ID '" + targetChannelId + "' was not found.");
                    return;
                }
                plugin.getTicketModule().postPanel(channel);
                reply(sender, "Ticket panel posted in <#" + targetChannelId + ">.");
            } catch (Exception e) {
                reply(sender, "Failed to post panel: " + e.getMessage());
            }
        });
    }

    private void handleLockdown(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }
        if (plugin.getAntiRaidModule() == null) {
            sender.sendMessage("Anti-raid is disabled in config.yml.");
            return;
        }
        plugin.getAntiRaidModule().toggleLockdown(sender);
    }

    private void handleUpdate(CommandSender sender, String[] args) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }

        if (args.length >= 2) {
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "dismiss" -> {
                    if (sender instanceof Player player) {
                        dismissedUpdates.add(player.getUniqueId());
                    }
                    sender.sendMessage(plugin.getMessageManager().getRaw("prefix")
                            + "\u00a77Update notification dismissed for this session.");
                    return;
                }
                case "check" -> {
                    runManualUpdateCheck(sender);
                    return;
                }
            }
        }

        sender.sendMessage("Current: v" + plugin.getDescription().getVersion());
        if (plugin.getConfigManager().getBoolean("misc.update-checker", true)) {
            sender.sendMessage("Update checker: enabled. Use /zdiscord update check to query now.");
        } else {
            sender.sendMessage("Update checker: disabled in config.yml.");
        }
    }

    private void runManualUpdateCheck(CommandSender sender) {
        plugin.getPlatformAdapter().runAsync(() -> {
            try {
                String latest = UpdateChecker.fetchLatestSync();
                if (latest == null) {
                    reply(sender, "Could not reach the DemonZ or Modrinth API right now.");
                } else if (UpdateChecker.isNewer(latest, plugin.getDescription().getVersion())) {
                    reply(sender, "\u00a7aLatest version: v" + latest
                            + " (you are running v" + plugin.getDescription().getVersion() + ")");
                } else {
                    reply(sender, "\u00a7aYou are running the latest version (v"
                            + plugin.getDescription().getVersion() + ").");
                }
            } catch (Exception e) {
                reply(sender, "Update check failed: " + e.getMessage());
            }
        });
    }

    public boolean isDismissed(UUID playerId) {
        return dismissedUpdates.contains(playerId);
    }

    private void reply(CommandSender sender, String message) {
        if (sender instanceof Player player) {
            plugin.getPlatformAdapter().runForEntity(player, () -> player.sendMessage(message));
        } else {
            plugin.getPlatformAdapter().runSync(() -> sender.sendMessage(message));
        }
    }

    private void handleDiagnostics(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }

        sender.sendMessage("");
        sender.sendMessage("\u00a7bZDiscord diagnostics\u00a77 (read-only)");

        var storage = plugin.getStorageManager();
        String storageLine = "  Storage: " + storage.getTypeName();
        int pending = storage.pendingWriteCount();
        if (pending > 0) {
            storageLine += " \u00a7e(" + pending + " writes not yet persisted)";
        } else if (pending == 0) {
            storageLine += " \u00a7a(all writes flushed)";
        }
        sender.sendMessage(storageLine);

        boolean connected = plugin.getBotManager() != null && plugin.getBotManager().isConnected();
        if (connected) {
            long ping = plugin.getBotManager().getJda().getGatewayPing();
            sender.sendMessage("  Discord: connected, gateway ping " + ping + "ms");
            if (plugin.getWebhookManager() != null) {
                sender.sendMessage("  Webhooks active: "
                        + plugin.getWebhookManager().getWebhookCount());
            }
        } else {
            sender.sendMessage("  Discord: \u00a7cnot connected");
        }

        var server = plugin.getServerPlatform();
        if (server != null) {
            sender.sendMessage("  Server: " + server.software() + " " + server.minecraftVersion()
                    + " | Java " + server.javaMajor()
                    + " | Loaders: " + server.loaderSummary()
                    + (server.hybrid() ? " \u00a7e(hybrid)" : ""));
            if (!server.minecraftSupported()) {
                sender.sendMessage("  \u00a7eMinecraft " + server.minecraftVersion()
                        + " is outside the tested 26.1-26.4.1 range");
            }
            if (!server.javaSupported()) {
                sender.sendMessage("  \u00a7eJava " + server.javaMajor()
                        + " is below the required Java " + dev.demonz.zdiscord.util.ServerPlatform.MIN_JAVA_MAJOR);
            }
        }
        sender.sendMessage("  SkinsRestorer: "
                + (SkinUtil.isAvailable() ? "\u00a7ahooked" : "\u00a77not installed"));
        if (SkinUtil.isGeyserPresent()) {
            int bedrock = countBedrockPlayers();
            sender.sendMessage("  Geyser/Floodgate: \u00a7adetected\u00a77, "
                    + bedrock + " Bedrock player(s) online right now");
        } else {
            sender.sendMessage("  Geyser/Floodgate: not installed");
        }

        sender.sendMessage("  Logging: " + (ZLogger.isDebugMode()
                ? "\u00a7eDEBUG (logging.debug: true)" : "normal (logging.level)"));
        sender.sendMessage("  Modules: status=" + onOff(plugin.getStatusModule() != null)
                + " live-stats=" + onOff(plugin.getLiveStatsModule() != null)
                + " leaderboard=" + onOff(plugin.getLeaderboardModule() != null)
                + " tickets=" + onOff(plugin.getTicketModule() != null)
                + " link=" + onOff(plugin.getLinkModule() != null)
                + " anti-raid=" + onOff(plugin.getAntiRaidModule() != null)
                + " halloween=" + onOff(plugin.getHalloweenModule() != null)
                + " winter=" + onOff(plugin.getWinterModule() != null)
                + " role-sync=" + onOff(plugin.getRoleSyncModule() != null)
                + " festivals=" + onOff(plugin.getFestivalModule() != null));
        sender.sendMessage("");
    }

    private int countBedrockPlayers() {
        try {
            return plugin.getPlatformAdapter().supplySync(() -> {
                int n = 0;
                for (var p : plugin.getServer().getOnlinePlayers()) {
                    if (SkinUtil.isBedrockUuid(p.getUniqueId())) n++;
                }
                return n;
            });
        } catch (Exception e) {
            return -1;
        }
    }

    private String onOff(boolean b) {
        return b ? "on" : "off";
    }

    private void handleDump(CommandSender sender) {
        if (!sender.hasPermission("zdiscord.admin")) {
            sender.sendMessage(plugin.getMessageManager().get("no-permission"));
            return;
        }

        File dumpFile = new File(plugin.getDataFolder(), "dump-" + System.currentTimeMillis() + ".txt");
        try (PrintWriter out = new PrintWriter(new FileWriter(dumpFile))) {
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            out.println("ZDiscord support dump");
            out.println("Generated: " + timestamp);
            out.println();

            out.println("Server: " + plugin.getServer().getName() + " " + plugin.getServer().getVersion());
            out.println("Platform: " + plugin.getPlatformAdapter().getPlatformName());
            var server = plugin.getServerPlatform();
            if (server != null) {
                out.println("Server software: " + server.software());
                out.println("Minecraft: " + server.minecraftVersion()
                        + (server.minecraftSupported() ? " (supported)" : " (outside 26.1-26.4.1)"));
                out.println("Bukkit: " + server.bukkitVersion());
                out.println("Mod loaders: " + server.loaderSummary()
                        + (server.hybrid() ? " (hybrid)" : ""));
                if (!server.loaderVersions().isEmpty()) {
                    out.println("Loader versions: " + server.loaderVersions());
                }
                if (!server.loadedMods().isEmpty()) {
                    out.println("Loaded mods: " + String.join(", ", server.loadedMods()));
                }
                out.println("Java major: " + server.javaMajor()
                        + (server.javaSupported() ? " (supported)" : " (unsupported)"));
            }
            out.println("ZDiscord: v" + plugin.getDescription().getVersion());
            out.println("Java: " + System.getProperty("java.version"));
            out.println("OS: " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
            out.println("Online players: " + plugin.getServer().getOnlinePlayers().size());
            out.println();

            out.println("Discord bot");
            boolean connected = plugin.getBotManager() != null && plugin.getBotManager().isConnected();
            out.println("  Connected: " + connected);
            if (connected) {
                var jda = plugin.getBotManager().getJda();
                if (jda != null) {
                    out.println("  Bot name: " + jda.getSelfUser().getName());
                    out.println("  Gateway ping: " + jda.getGatewayPing() + "ms");
                    out.println("  Guilds: " + jda.getGuilds().size());
                }
            }
            out.println();

            out.println("Modules");
            out.println("  Status:       " + (plugin.getStatusModule() != null ? "on" : "off"));
            out.println("  Leaderboard:  " + (plugin.getLeaderboardModule() != null ? "on" : "off"));
            out.println("  Tickets:      " + (plugin.getTicketModule() != null ? "on" : "off"));
            out.println("  Linking:      " + (plugin.getLinkModule() != null ? "on" : "off"));
            out.println("  Anti-raid:    " + (plugin.getAntiRaidModule() != null ? "on" : "off"));
            out.println("  Performance:  " + (plugin.getPerformanceModule() != null ? "on" : "off"));
            out.println("  Cmd logger:   " + (plugin.getCommandLoggerModule() != null ? "on" : "off"));
            out.println("  Staff chat:   " + (plugin.getStaffChatModule() != null ? "on" : "off"));
            out.println("  Voice status: " + (plugin.getVoiceStatusModule() != null ? "on" : "off"));
            out.println("  Halloween:    " + (plugin.getHalloweenModule() != null ? "on" : "off"));
            out.println("  Winter:       " + (plugin.getWinterModule() != null ? "on" : "off"));
            out.println("  Role sync:    " + (plugin.getRoleSyncModule() != null ? "on" : "off"));
            out.println("  Festivals:    " + (plugin.getFestivalModule() != null ? "on" : "off"));
            out.println();

            out.println("Config");
            out.println("  Guild ID: " + plugin.getConfigManager().getString("bot.guild-id", "not set"));
            out.println("  Chat channel: " + plugin.getConfigManager().getString("channels.chat", "not set"));
            out.println("  Webhooks: " + plugin.getConfigManager().getBoolean("chat.use-webhooks", true));
            out.println("  Link required: " + plugin.getConfigManager().getBoolean("linking.required", false));
            out.println("  Config version: " + plugin.getConfigManager().getInt("config-version", 0));
            out.println();

            sender.sendMessage("Dump saved to " + dumpFile.getName()
                    + ". Share this file with support for troubleshooting.");
        } catch (Exception e) {
            sender.sendMessage("Failed to create dump: " + e.getMessage());
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>();
            if (sender.hasPermission("zdiscord.admin")) {
                subs.addAll(Arrays.asList("reload", "status", "diagnostics", "panel", "lockdown", "update", "dump"));
            }
            if (sender.hasPermission("zdiscord.link")) {
                subs.add("link");
                subs.add("unlink");
            }
            if (sender.hasPermission("zdiscord.embed")) {
                subs.add("embed");
            }
            if (sender.hasPermission("zdiscord.ticket")) {
                subs.add("ticket");
            }
            if (sender.hasPermission("zdiscord.halloween")) {
                subs.add("halloween");
            }
            if (sender.hasPermission("zdiscord.winter")) {
                subs.add("winter");
            }
            if (sender.hasPermission("zdiscord.festivals")) {
                subs.add("festivals");
            }
            if (sender.hasPermission("zdiscord.roles")) {
                subs.add("roles");
            }
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && "update".equalsIgnoreCase(args[0]) && sender.hasPermission("zdiscord.admin")) {
            return Arrays.asList("check", "dismiss").stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && "halloween".equalsIgnoreCase(args[0])
                && sender.hasPermission("zdiscord.halloween")) {
            return List.of("status", "top").stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && "winter".equalsIgnoreCase(args[0])
                && sender.hasPermission("zdiscord.winter")) {
            return List.of("status", "top").stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && "roles".equalsIgnoreCase(args[0])
                && sender.hasPermission("zdiscord.roles")) {
            return List.of("status", "list", "sync").stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 3 && "roles".equalsIgnoreCase(args[0])
                && "sync".equalsIgnoreCase(args[1])
                && sender.hasPermission("zdiscord.roles")) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .map(org.bukkit.entity.Player::getName)
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 2 && "festivals".equalsIgnoreCase(args[0])
                && sender.hasPermission("zdiscord.festivals")) {
            List<String> options = new ArrayList<>();
            options.add("status");
            if (plugin.getFestivalModule() != null) {
                for (var festival : plugin.getFestivalModule().festivals()) {
                    options.add(festival.id());
                }
            }
            return options.stream()
                    .filter(s -> s.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        return Collections.emptyList();
    }
}
