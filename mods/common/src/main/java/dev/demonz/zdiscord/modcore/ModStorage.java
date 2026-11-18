package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.storage.StorageManager;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

public final class ModStorage implements StorageManager {

    private final Path dataDir;
    private final Logger logger;
    private final Map<String, Map<String, Object>> files = new HashMap<>();

    public ModStorage(Path configRoot, Logger logger) {
        this.dataDir = configRoot.resolve("zdiscord").resolve("data");
        this.logger = logger;
    }

    public Path dataDir() {
        return dataDir;
    }

    public Path pluginRoot() {
        return dataDir.getParent();
    }

    @Override
    public void init() {
        try {
            Files.createDirectories(dataDir);
        } catch (IOException failure) {
            logger.warning("Could not create storage directory: " + failure.getMessage());
        }
        for (String name : List.of("linked_accounts.yml", "leaderboard_data.yml", "plugin_data.yml",
                "player_activity.yml", "advancement_unlocks.yml", "player_follows.yml",
                "player_names.yml")) {
            files.put(name, load(name));
        }
        logger.info("Storage: YAML file storage");
    }

    @Override
    public void shutdown() {
        synchronized (files) {
            for (Map.Entry<String, Map<String, Object>> entry : files.entrySet()) {
                save(entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public String getTypeName() {
        return "YAML";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> load(String name) {
        Path file = dataDir.resolve(name);
        if (!Files.exists(file)) return new LinkedHashMap<>();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object parsed = new Yaml().load(reader);
            if (!(parsed instanceof Map<?, ?> map)) return new LinkedHashMap<>();
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        } catch (IOException | RuntimeException failure) {
            logger.warning("Could not load " + name + ": " + failure.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private void save(String name, Map<String, Object> data) {
        try {
            Files.createDirectories(dataDir);
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setIndent(2);
            options.setWidth(1000);
            try (var writer = Files.newBufferedWriter(dataDir.resolve(name), StandardCharsets.UTF_8)) {
                new Yaml(options).dump(data, writer);
            }
        } catch (IOException failure) {
            logger.warning("Could not save " + name + ": " + failure.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> section(String file, String... path) {
        Map<String, Object> current = files.computeIfAbsent(file, ignored -> new LinkedHashMap<>());
        for (String segment : path) {
            Object next = current.get(segment);
            if (!(next instanceof Map<?, ?>)) {
                Map<String, Object> created = new LinkedHashMap<>();
                current.put(segment, created);
                current = created;
            } else {
                current = (Map<String, Object>) next;
            }
        }
        return current;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> find(String file, String... path) {
        Map<String, Object> current = files.get(file);
        if (current == null) return null;
        for (String segment : path) {
            Object next = current.get(segment);
            if (!(next instanceof Map<?, ?>)) return null;
            current = (Map<String, Object>) next;
        }
        return current;
    }

    private synchronized void persist(String file) {
        save(file, files.getOrDefault(file, Map.of()));
    }

    private long number(Object value, long fallback) {
        return value instanceof Number n ? n.longValue() : fallback;
    }

    @Override
    public synchronized Map<UUID, String> loadLinks() {
        Map<UUID, String> out = new HashMap<>();
        Map<String, Object> links = find("linked_accounts.yml", "links");
        if (links == null) return out;
        for (Map.Entry<String, Object> entry : links.entrySet()) {
            try {
                String discord = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
                if (!discord.isBlank()) out.put(UUID.fromString(entry.getKey()), discord);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    @Override
    public synchronized void saveLink(UUID playerUUID, String discordId) {
        section("linked_accounts.yml", "links").put(playerUUID.toString(), discordId);
        persist("linked_accounts.yml");
    }

    @Override
    public synchronized void removeLink(UUID playerUUID) {
        Map<String, Object> links = find("linked_accounts.yml", "links");
        if (links != null) links.remove(playerUUID.toString());
        persist("linked_accounts.yml");
    }

    @Override
    public synchronized Map<UUID, Map<String, Long>> loadStats() {
        Map<UUID, Map<String, Long>> out = new HashMap<>();
        Map<String, Object> stats = find("leaderboard_data.yml", "stats");
        if (stats == null) return out;
        for (Map.Entry<String, Object> entry : stats.entrySet()) {
            try {
                UUID uuid = UUID.fromString(entry.getKey());
                Map<String, Long> playerStats = new HashMap<>();
                if (entry.getValue() instanceof Map<?, ?> inner) {
                    for (Map.Entry<?, ?> stat : inner.entrySet()) {
                        playerStats.put(String.valueOf(stat.getKey()), number(stat.getValue(), 0L));
                    }
                }
                out.put(uuid, playerStats);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    @Override
    public synchronized void saveStat(UUID playerUUID, String stat, long value) {
        section("leaderboard_data.yml", "stats", playerUUID.toString()).put(stat, value);
        persist("leaderboard_data.yml");
    }

    @Override
    public synchronized List<Map.Entry<UUID, Long>> getTopStats(String stat, int limit) {
        return loadStats().entrySet().stream()
                .filter(e -> e.getValue().containsKey(stat))
                .map(e -> Map.entry(e.getKey(), e.getValue().get(stat)))
                .sorted(Map.Entry.<UUID, Long>comparingByValue().reversed())
                .limit(limit)
                .toList();
    }

    @Override
    public String getData(String key) {
        return getData(key, null);
    }

    @Override
    public synchronized String getData(String key, String defaultValue) {
        Object value = nestedGet("plugin_data.yml", "data", key);
        return value == null ? defaultValue : String.valueOf(value);
    }

    @Override
    public synchronized int getDataInt(String key, int defaultValue) {
        Object value = nestedGet("plugin_data.yml", "data", key);
        return value instanceof Number n ? n.intValue() : defaultValue;
    }

    @Override
    public synchronized void setData(String key, String value) {
        nestedSet("plugin_data.yml", "data", key, value);
        persist("plugin_data.yml");
    }

    @Override
    public synchronized void setData(String key, int value) {
        nestedSet("plugin_data.yml", "data", key, value);
        persist("plugin_data.yml");
    }

    private Object nestedGet(String file, String rootKey, String dottedKey) {
        Map<String, Object> current = find(file, rootKey);
        if (current == null) return null;
        Object value = null;
        for (String segment : dottedKey.split("\\.")) {
            if (current == null) return null;
            value = current.get(segment);
            current = value instanceof Map<?, ?> m ? castMap(m) : null;
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private void nestedSet(String file, String rootKey, String dottedKey, Object value) {
        Map<String, Object> current = section(file, rootKey);
        String[] segments = dottedKey.split("\\.");
        for (int i = 0; i < segments.length - 1; i++) {
            Object next = current.get(segments[i]);
            if (!(next instanceof Map<?, ?>)) {
                Map<String, Object> created = new LinkedHashMap<>();
                current.put(segments[i], created);
                current = created;
            } else {
                current = (Map<String, Object>) next;
            }
        }
        current.put(segments[segments.length - 1], value);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    @Override
    public synchronized void setLastSeen(UUID playerUUID, long millis) {
        Map<String, Object> entry = section("player_activity.yml", "activity", playerUUID.toString());
        long current = number(entry.get("lastSeen"), 0L);
        if (millis > current) entry.put("lastSeen", millis);
        persist("player_activity.yml");
    }

    @Override
    public synchronized long getLastSeen(UUID playerUUID) {
        Map<String, Object> entry = find("player_activity.yml", "activity", playerUUID.toString());
        return entry == null ? 0L : number(entry.get("lastSeen"), 0L);
    }

    @Override
    public synchronized void setFirstJoin(UUID playerUUID, long millis) {
        Map<String, Object> entry = section("player_activity.yml", "activity", playerUUID.toString());
        entry.putIfAbsent("firstJoin", millis);
        persist("player_activity.yml");
    }

    @Override
    public synchronized long getFirstJoin(UUID playerUUID) {
        Map<String, Object> entry = find("player_activity.yml", "activity", playerUUID.toString());
        return entry == null ? 0L : number(entry.get("firstJoin"), 0L);
    }

    @Override
    public synchronized void incrementSessions(UUID playerUUID) {
        Map<String, Object> entry = section("player_activity.yml", "activity", playerUUID.toString());
        entry.put("sessions", number(entry.get("sessions"), 0L) + 1);
        persist("player_activity.yml");
    }

    @Override
    public synchronized long getSessions(UUID playerUUID) {
        Map<String, Object> entry = find("player_activity.yml", "activity", playerUUID.toString());
        return entry == null ? 0L : number(entry.get("sessions"), 0L);
    }

    @Override
    public synchronized void recordAdvancementUnlock(UUID playerUUID, String advancementKey) {
        recordAdvancementUnlockIfNew(playerUUID, advancementKey);
    }

    @Override
    public synchronized boolean recordAdvancementUnlockIfNew(UUID playerUUID, String advancementKey) {
        Map<String, Object> entry = section("advancement_unlocks.yml", "players", playerUUID.toString(),
                "advancements");
        if (entry.containsKey(advancementKey)) return false;
        entry.put(advancementKey, System.currentTimeMillis());
        persist("advancement_unlocks.yml");
        return true;
    }

    @Override
    public synchronized int getPlayerAdvancementCount(UUID playerUUID) {
        Map<String, Object> entry = find("advancement_unlocks.yml", "players", playerUUID.toString(),
                "advancements");
        return entry == null ? 0 : entry.size();
    }

    @Override
    public synchronized int getAdvancementUnlockerCount(String advancementKey) {
        Map<String, Object> players = find("advancement_unlocks.yml", "players");
        if (players == null) return 0;
        int count = 0;
        for (Object value : players.values()) {
            if (value instanceof Map<?, ?> player && player.get("advancements") instanceof Map<?, ?> advs
                    && advs.containsKey(advancementKey)) {
                count++;
            }
        }
        return count;
    }

    @Override
    public synchronized int getAdvancementActivePlayerCount() {
        Map<String, Object> players = find("advancement_unlocks.yml", "players");
        return players == null ? 0 : players.size();
    }

    @Override
    public synchronized void addFollower(UUID playerUUID, String discordId) {
        List<String> followers = stringList(section("player_follows.yml", "followers"),
                playerUUID.toString());
        if (!followers.contains(discordId)) followers.add(discordId);
        section("player_follows.yml", "followers").put(playerUUID.toString(), followers);
        List<String> following = stringList(section("player_follows.yml", "following"), discordId);
        if (!following.contains(playerUUID.toString())) following.add(playerUUID.toString());
        section("player_follows.yml", "following").put(discordId, following);
        persist("player_follows.yml");
    }

    @Override
    public synchronized void removeFollower(UUID playerUUID, String discordId) {
        Map<String, Object> followers = find("player_follows.yml", "followers");
        if (followers != null) {
            List<String> list = stringList(followers, playerUUID.toString());
            list.remove(discordId);
            followers.put(playerUUID.toString(), list);
        }
        Map<String, Object> following = find("player_follows.yml", "following");
        if (following != null) {
            List<String> list = stringList(following, discordId);
            list.remove(playerUUID.toString());
            following.put(discordId, list);
        }
        persist("player_follows.yml");
    }

    @Override
    public synchronized Set<String> getFollowers(UUID playerUUID) {
        Map<String, Object> followers = find("player_follows.yml", "followers");
        if (followers == null) return Set.of();
        return new HashSet<>(stringList(followers, playerUUID.toString()));
    }

    @Override
    public synchronized Set<UUID> getFollowedPlayers(String discordId) {
        Map<String, Object> following = find("player_follows.yml", "following");
        if (following == null) return Set.of();
        Set<UUID> result = new HashSet<>();
        for (String value : stringList(following, discordId)) {
            try {
                result.add(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }

    @Override
    public synchronized boolean isFollowing(UUID playerUUID, String discordId) {
        return getFollowers(playerUUID).contains(discordId);
    }

    @Override
    public synchronized List<Map.Entry<UUID, Integer>> getTopFollowedPlayers(int limit) {
        Map<String, Object> followers = find("player_follows.yml", "followers");
        if (followers == null) return List.of();
        List<Map.Entry<UUID, Integer>> result = new ArrayList<>();
        for (Map.Entry<String, Object> entry : followers.entrySet()) {
            try {
                UUID uuid = UUID.fromString(entry.getKey());
                Map<String, Object> holder = Map.of(entry.getKey(), entry.getValue());
                result.add(Map.entry(uuid, stringList(holder, entry.getKey()).size()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        result.sort(Map.Entry.<UUID, Integer>comparingByValue().reversed());
        return result.stream().limit(limit).toList();
    }

    public synchronized void storePlayerName(UUID playerId, String name) {
        if (playerId == null || name == null || name.isBlank()) return;
        section("player_names.yml", "names").put(playerId.toString(), name);
        persist("player_names.yml");
    }

    public synchronized String findPlayerName(UUID playerId) {
        if (playerId == null) return null;
        Map<String, Object> names = find("player_names.yml", "names");
        if (names == null) return null;
        Object value = names.get(playerId.toString());
        return value == null ? null : String.valueOf(value);
    }

    public synchronized UUID findPlayerUuid(String name) {
        if (name == null || name.isBlank()) return null;
        Map<String, Object> names = find("player_names.yml", "names");
        if (names == null) return null;
        for (Map.Entry<String, Object> entry : names.entrySet()) {
            if (entry.getValue() != null && name.equalsIgnoreCase(String.valueOf(entry.getValue()))) {
                try {
                    return UUID.fromString(entry.getKey());
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
    }

    public synchronized String loadRootValue(String fileName, String key) {
        Path file = pluginRoot().resolve(fileName);
        if (!Files.exists(file)) return null;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object parsed = new Yaml().load(reader);
            if (!(parsed instanceof Map<?, ?> map)) return null;
            Object value = map.get(key);
            return value == null ? null : String.valueOf(value);
        } catch (IOException | RuntimeException failure) {
            return null;
        }
    }

    public synchronized void saveRootValue(String fileName, String key, String value) {
        Path file = pluginRoot().resolve(fileName);
        Map<String, Object> data = new LinkedHashMap<>();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                Object parsed = new Yaml().load(reader);
                if (parsed instanceof Map<?, ?> map) {
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        data.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }
        if (value == null) data.remove(key);
        else data.put(key, value);
        try {
            Files.createDirectories(pluginRoot());
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setIndent(2);
            options.setWidth(1000);
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new Yaml(options).dump(data, writer);
            }
        } catch (IOException failure) {
            logger.warning("Could not save " + fileName + ": " + failure.getMessage());
        }
    }

    public synchronized Map<String, Object> loadRootMap(String fileName) {
        Path file = pluginRoot().resolve(fileName);
        if (!Files.exists(file)) return new LinkedHashMap<>();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object parsed = new Yaml().load(reader);
            if (!(parsed instanceof Map<?, ?> map)) return new LinkedHashMap<>();
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        } catch (IOException | RuntimeException failure) {
            return new LinkedHashMap<>();
        }
    }

    public synchronized void saveRootMap(String fileName, Map<String, Object> data) {
        try {
            Files.createDirectories(pluginRoot());
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setIndent(2);
            options.setWidth(1000);
            try (var writer = Files.newBufferedWriter(pluginRoot().resolve(fileName), StandardCharsets.UTF_8)) {
                new Yaml(options).dump(data, writer);
            }
        } catch (IOException failure) {
            logger.warning("Could not save " + fileName + ": " + failure.getMessage());
        }
    }

    private List<String> stringList(Map<String, Object> map, String key) {
        List<String> result = new ArrayList<>();
        Object value = map.get(key);
        if (value instanceof List<?> list) {
            for (Object item : list) result.add(item == null ? "" : String.valueOf(item));
        }
        return result;
    }
}
