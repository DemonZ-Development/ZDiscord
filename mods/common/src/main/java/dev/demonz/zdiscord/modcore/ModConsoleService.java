package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public final class ModConsoleService {

    private static final int MAX_BATCH_CHARS = 1900;
    private static final int MAX_LINE_CHARS = 200;
    private static final int MAX_BUFFER_LINES = 5_000;
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(password|token|secret|key|credential|auth)[=: ]+\\S+");
    private static final Set<String> NEVER_ALLOWED = Set.of(
            "stop", "restart", "reload", "op", "deop", "execute", "function",
            "sudo", "plugman", "pluginmanager", "lp", "luckperms", "pex", "permissions");
    private static final Set<String> DEFAULT_ALLOWED = Set.of(
            "say", "msg", "tell", "w", "whisper", "r", "reply",
            "list", "tps", "seed", "help", "?",
            "weather", "time", "difficulty", "gamerule",
            "give", "clear", "effect", "enchant",
            "teleport", "tp", "summon",
            "gamemode", "xp", "experience",
            "whitelist", "ban", "banlist", "pardon",
            "kick", "kill", "spawnpoint", "setblock", "fill",
            "title", "advancement", "attribute", "bossbar",
            "particle", "playsound", "stopsound");

    private final ModRuntime runtime;
    private final ConcurrentLinkedQueue<String> buffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger bufferedLines = new AtomicInteger();
    private Handler julHandler;
    private ScheduledFuture<?> flushTask;
    private volatile boolean running;

    public ModConsoleService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public synchronized void start() {
        stopTask();
        String channelId = runtime.config().getString("channels.console", "").trim();
        if (channelId.isEmpty() || channelId.startsWith("YOUR_")) {
            running = false;
            detachJul();
            return;
        }
        running = true;
        attachJul();
        attachLog4j();
        flushTask = runtime.scheduleAtFixedRate(this::flushBuffer, 2L, 2L, TimeUnit.SECONDS);
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        detachJul();
        flushBuffer();
        running = false;
        stopTask();
    }

    private void stopTask() {
        if (flushTask != null) {
            flushTask.cancel(false);
            flushTask = null;
        }
    }

    private void attachJul() {
        if (julHandler != null) return;
        julHandler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record == null || record.getMessage() == null) return;
                String name = record.getLoggerName();
                if (name != null && name.contains("ZDiscord")) return;
                enqueue("[" + record.getLevel().getName() + "] " + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger.getLogger("").addHandler(julHandler);
    }

    private void detachJul() {
        if (julHandler != null) {
            Logger.getLogger("").removeHandler(julHandler);
            julHandler = null;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void attachLog4j() {
        try {
            Class<?> managerClass = Class.forName("org.apache.logging.log4j.LogManager");
            Object rootLogger = managerClass.getMethod("getRootLogger").invoke(null);
            Class<?> appenderClass = Class.forName("org.apache.logging.log4j.core.Appender");
            String appenderName = "ZDiscordConsole";
            Method getAppenders = rootLogger.getClass().getMethod("getAppenders");
            Object map = getAppenders.invoke(rootLogger);
            if (map instanceof java.util.Map<?, ?> appenders && appenders.containsKey(appenderName)) {
                return;
            }
            Object proxy = Proxy.newProxyInstance(
                    appenderClass.getClassLoader(),
                    new Class<?>[]{appenderClass},
                    (obj, method, args) -> {
                        String m = method.getName();
                        if ("getName".equals(m)) return appenderName;
                        if ("getLayout".equals(m)) return null;
                        if ("getHandler".equals(m)) return null;
                        if ("isStarted".equals(m)) return running;
                        if ("isStopped".equals(m)) return !running;
                        if ("ignoreExceptions".equals(m)) return true;
                        if ("getState".equals(m)) {
                            Class<?> stateClass = Class.forName("org.apache.logging.log4j.core.LifeCycle$State");
                            return Enum.valueOf(stateClass.asSubclass(Enum.class), running ? "STARTED" : "STOPPED");
                        }
                        if ("append".equals(m) && args != null && args.length == 1 && args[0] != null) {
                            Object event = args[0];
                            String loggerName = String.valueOf(event.getClass().getMethod("getLoggerName").invoke(event));
                            if (loggerName.contains("ZDiscord")) return null;
                            String level = String.valueOf(event.getClass().getMethod("getLevel").invoke(event));
                            Object msgObj = event.getClass().getMethod("getMessage").invoke(event);
                            if (msgObj != null) {
                                String text = String.valueOf(msgObj.getClass().getMethod("getFormattedMessage").invoke(msgObj));
                                enqueue("[" + level + "] " + text);
                            }
                            return null;
                        }
                        if (method.getReturnType() == boolean.class) return false;
                        return null;
                    });
            rootLogger.getClass().getMethod("addAppender", appenderClass).invoke(rootLogger, proxy);
        } catch (Throwable ignored) {
        }
    }

    public void enqueue(String rawLine) {
        if (!running || rawLine == null || rawLine.isBlank()) return;
        String clean = ModMessages.stripLegacy(rawLine);
        if (SENSITIVE_PATTERN.matcher(clean).find()) return;
        buffer.add(clean);
        int size = bufferedLines.incrementAndGet();
        while (size > MAX_BUFFER_LINES && buffer.poll() != null) {
            size = bufferedLines.decrementAndGet();
        }
    }

    private void flushBuffer() {
        if (!running || buffer.isEmpty() || !runtime.bot().isConnected()) return;
        TextChannel channel = runtime.bot().channel("channels.console");
        if (channel == null) {
            buffer.clear();
            bufferedLines.set(0);
            return;
        }
        StringBuilder batch = new StringBuilder();
        String line;
        while ((line = buffer.poll()) != null) {
            bufferedLines.updateAndGet(v -> Math.max(0, v - 1));
            if (line.length() > MAX_LINE_CHARS) {
                line = line.substring(0, MAX_LINE_CHARS - 3) + "...";
            }
            if (batch.length() + line.length() + 1 > MAX_BATCH_CHARS) {
                sendBatch(channel, batch.toString());
                batch = new StringBuilder();
            }
            batch.append(line).append('\n');
        }
        if (batch.length() > 0) sendBatch(channel, batch.toString());
    }

    private void sendBatch(TextChannel channel, String content) {
        String safe = content.replace("```", "``\u200b`").replace("@", "@\u200b");
        channel.sendMessage("```\n" + safe + "```").queue(ignored -> { }, err -> { });
    }

    public boolean handleDiscordCommand(MessageReceivedEvent event) {
        String consoleChannelId = runtime.config().getString("channels.console", "").trim();
        if (consoleChannelId.isEmpty() || !consoleChannelId.equals(event.getChannel().getId())) {
            return false;
        }
        if (event.getAuthor().isBot() || event.isWebhookMessage()) return true;
        String prefix = runtime.config().getString("misc.console-prefix", "!");
        String content = event.getMessage().getContentRaw();
        if (!content.startsWith(prefix)) return true;

        String requiredRoleId = runtime.config().getString("misc.console-role", "").trim();
        if (requiredRoleId.isEmpty()) {
            event.getMessage().reply(ModMessages.stripLegacy(runtime.messages().getRaw("console-disabled"))).queue();
            return true;
        }
        Member member = event.getMember();
        if (member == null || (!member.hasPermission(Permission.ADMINISTRATOR)
                && member.getRoles().stream().noneMatch(r -> r.getId().equals(requiredRoleId)))) {
            event.getMessage().reply(ModMessages.stripLegacy(runtime.messages().getRaw("console-denied"))).queue();
            return true;
        }
        String command = content.substring(prefix.length()).trim();
        if (command.isEmpty()) return true;
        String base = command.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        int colon = base.indexOf(':');
        if (colon >= 0) base = base.substring(colon + 1);
        if (!isAllowed(base)) {
            event.getMessage().reply("That command is not on the Discord console allowlist.").queue();
            return true;
        }
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) {
            adapter.dispatchConsole(command);
            event.getMessage().addReaction(Emoji.fromUnicode("\u2705")).queue(ignored -> { }, err -> { });
        }
        return true;
    }

    boolean isAllowed(String base) {
        if (base == null || NEVER_ALLOWED.contains(base.toLowerCase(Locale.ROOT))) return false;
        List<String> configured = runtime.config().getStringList("misc.console-allowed-commands");
        Set<String> allowed;
        if (configured.isEmpty()) {
            allowed = DEFAULT_ALLOWED;
        } else {
            allowed = new HashSet<>();
            for (String entry : configured) allowed.add(entry.toLowerCase(Locale.ROOT));
        }
        return allowed.contains(base.toLowerCase(Locale.ROOT));
    }

    public static boolean isPermanentlyDenied(String command) {
        return command != null && NEVER_ALLOWED.contains(command.toLowerCase(Locale.ROOT));
    }
}
