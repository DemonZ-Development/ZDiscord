package dev.demonz.zdiscord.modcore;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class ModCraftyAIService implements AutoCloseable {

    private record Settings(boolean enabled, String endpoint, String key, String guild,
                            Set<String> channels, Set<String> roles) {
    }

    private final ModRuntime runtime;
    private final ThreadPoolExecutor requests = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), task -> {
        Thread thread = new Thread(task, "ZDiscord-Mod-CraftyAI");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();
    private volatile Settings settings;

    public ModCraftyAIService(ModRuntime runtime) {
        this.runtime = runtime;
        reload();
    }

    public void reload() {
        ModConfig config = runtime.config();
        settings = new Settings(
                config.getBoolean("craftyai.enabled", false),
                config.getString("craftyai.endpoint", "https://craftyai-gateway.craftyauth.workers.dev/v1/developer/chat"),
                config.getString("craftyai.api-key", ""),
                config.getString("bot.guild-id", ""),
                Set.copyOf(config.getStringList("craftyai.allowed-channels")),
                Set.copyOf(config.getStringList("craftyai.allowed-roles")));
    }

    public void handle(SlashCommandInteractionEvent event) {
        Settings current = settings;
        if (!current.enabled()) {
            reject(event, "CraftyAI is disabled. Ask your server administrator to enable it.");
            return;
        }
        if (event.getGuild() == null || !current.guild().equals(event.getGuild().getId())
                || event.getMember() == null) {
            reject(event, "Use this command in the configured server.");
            return;
        }
        if (!current.channels().isEmpty() && !current.channels().contains(event.getChannel().getId())) {
            reject(event, "CraftyAI is not enabled in this channel.");
            return;
        }
        if (!current.roles().isEmpty()
                && event.getMember().getRoles().stream().noneMatch(r -> current.roles().contains(r.getId()))) {
            reject(event, "Your roles do not allow CraftyAI access.");
            return;
        }
        String prompt = event.getOption("question") == null ? "" : event.getOption("question").getAsString().trim();
        if (prompt.isEmpty() || prompt.length() > 4000) {
            reject(event, "Use a question of 1 to 4000 characters.");
            return;
        }
        if (!current.key().matches("^cai_[a-zA-Z0-9_-]{16,128}$")) {
            reject(event, "CraftyAI needs a valid API key in the server configuration.");
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (cooldowns) {
            cooldowns.entrySet().removeIf(e -> e.getValue() <= now);
            String user = event.getUser().getId();
            if (cooldowns.containsKey(user)) {
                reject(event, "Please wait 15 seconds between CraftyAI questions.");
                return;
            }
            if (cooldowns.size() >= 4096 || requests.getQueue().remainingCapacity() == 0) {
                reject(event, "CraftyAI is busy. Try again shortly.");
                return;
            }
            cooldowns.put(user, now + 15_000L);
        }
        event.deferReply(true).queue(hook -> {
            try {
                requests.execute(() -> {
                    String answer;
                    try {
                        answer = ask(current.endpoint(), current.key(), prompt, runtime.version());
                    } catch (Exception failure) {
                        answer = "CraftyAI is unavailable. Try again shortly or ask an administrator to check the integration.";
                    }
                    if (!requests.isShutdown()) {
                        String trimmed = answer.length() > 1900 ? answer.substring(0, 1897) + "..." : answer;
                        hook.editOriginal(trimmed).setAllowedMentions(Collections.emptyList())
                                .queue(ignored -> { }, err -> { });
                    }
                });
            } catch (RejectedExecutionException busy) {
                hook.editOriginal("CraftyAI is busy. Try again shortly.").queue(ignored -> { }, err -> { });
            }
        }, err -> { });
    }

    private static void reject(SlashCommandInteractionEvent event, String message) {
        event.reply(message).setEphemeral(true).setAllowedMentions(Collections.emptyList())
                .queue(ignored -> { }, err -> { });
    }

    static String ask(String endpoint, String key, String prompt, String version) throws Exception {
        URI uri = URI.create(endpoint);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("A valid HTTPS endpoint is required");
        }
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + key);
            conn.setRequestProperty("User-Agent", "ZDiscord-CraftyAI/" + version);
            JsonObject payload = new JsonObject();
            payload.addProperty("prompt", prompt);
            try (var out = conn.getOutputStream()) {
                out.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = conn.getResponseCode();
            if (status == 429) return "CraftyAI's request quota has been reached. Please try again later.";
            if (status != 200) throw new IllegalStateException("CraftyAI request failed");
            try (var in = conn.getInputStream()) {
                byte[] bytes = in.readNBytes(65537);
                if (bytes.length > 65536) throw new IllegalStateException("Response too large");
                JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("answer")) {
                    throw new IllegalStateException("Invalid CraftyAI response");
                }
                JsonElement answerEl = parsed.getAsJsonObject().get("answer");
                if (!answerEl.isJsonPrimitive() || answerEl.getAsString().isBlank()) {
                    throw new IllegalStateException("Invalid CraftyAI response");
                }
                return answerEl.getAsString();
            }
        } finally {
            conn.disconnect();
        }
    }

    @Override
    public void close() {
        requests.shutdownNow();
        cooldowns.clear();
    }
}
