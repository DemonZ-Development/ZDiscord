package dev.demonz.zdiscord.modcore;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public final class ModConfig {

    public static final int CURRENT_VERSION = 18;
    static final String DEFAULT_CONFIG_RESOURCE = "/dev/demonz/zdiscord/defaults/config.yml";

    private final Path file;
    private final Logger logger;
    private Map<String, Object> root = new LinkedHashMap<>();

    public ModConfig(Path configRoot, Logger logger) {
        this.file = configRoot.resolve("zdiscord").resolve("config.yml");
        this.logger = logger;
        load();
    }

    public synchronized void reload() {
        load();
    }

    private void load() {
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                copyDefault();
            }
            Map<String, Object> loaded;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                loaded = readMap(reader);
            }
            root = loaded == null ? new LinkedHashMap<>() : loaded;
            if (isForeignFloodgateConfig(root)) {
                Path backup = file.resolveSibling("config.yml.bak");
                Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
                if (copyDefault()) {
                    logger.warning("Detected a foreign config.yml from an earlier resource collision. Backed it up to "
                            + backup.getFileName() + " and restored default ZDiscord config.yml.");
                    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        loaded = readMap(reader);
                    }
                    root = loaded == null ? new LinkedHashMap<>() : loaded;
                }
            }
            migrate();
        } catch (IOException failure) {
            logger.warning("Could not load config.yml: " + failure.getMessage());
            root = defaults();
        }
    }

    private boolean isForeignFloodgateConfig(Map<String, Object> map) {
        return map.containsKey("key-file-name")
                && map.containsKey("player-link")
                && map.get("disconnect") instanceof Map<?, ?>
                && !map.containsKey("bot")
                && !map.containsKey("channels");
    }

    private void migrate() {
        Map<String, Object> defaults = defaults();
        int current = getInt("config-version", 0);
        boolean changed = mergeMissing(root, defaults);
        if (current < CURRENT_VERSION) {
            root.put("config-version", CURRENT_VERSION);
            changed = true;
            logger.info("Configuration migrated to v" + CURRENT_VERSION
                    + "; new defaults added, existing values preserved.");
        }
        if (changed) {
            save();
        }
    }

    private Map<String, Object> defaults() {
        try (InputStream in = ModConfig.class.getResourceAsStream(DEFAULT_CONFIG_RESOURCE)) {
            if (in == null) {
                logger.warning("Bundled default config resource not found: " + DEFAULT_CONFIG_RESOURCE);
                return new LinkedHashMap<>();
            }
            try (Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
                Map<String, Object> map = readMap(reader);
                return map == null ? new LinkedHashMap<>() : map;
            }
        } catch (IOException failure) {
            logger.warning("Could not read bundled default config: " + failure.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private boolean copyDefault() throws IOException {
        try (InputStream in = ModConfig.class.getResourceAsStream(DEFAULT_CONFIG_RESOURCE)) {
            if (in == null) {
                logger.warning("Bundled default config resource not found: " + DEFAULT_CONFIG_RESOURCE);
                return false;
            }
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMap(Reader reader) {
        Object parsed = new Yaml().load(reader);
        if (!(parsed instanceof Map<?, ?> map)) return null;
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private boolean mergeMissing(Map<String, Object> target, Map<String, Object> source) {
        boolean changed = false;
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            Object sourceValue = entry.getValue();
            if (!target.containsKey(key)) {
                target.put(key, deepCopy(sourceValue));
                changed = true;
            } else if (sourceValue instanceof Map<?, ?> sourceMap
                    && target.get(key) instanceof Map<?, ?> targetMap) {
                Map<String, Object> targetTyped = (Map<String, Object>) targetMap;
                Map<String, Object> sourceTyped = new LinkedHashMap<>();
                for (Map.Entry<?, ?> sub : sourceMap.entrySet()) {
                    sourceTyped.put(String.valueOf(sub.getKey()), sub.getValue());
                }
                if (mergeMissing(targetTyped, sourceTyped)) changed = true;
            }
        }
        return changed;
    }

    @SuppressWarnings("unchecked")
    private Object deepCopy(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(String.valueOf(entry.getKey()), deepCopy(entry.getValue()));
            }
            return copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object item : list) copy.add(deepCopy(item));
            return copy;
        }
        return value;
    }

    public synchronized void save() {
        try {
            Files.createDirectories(file.getParent());
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            options.setIndent(2);
            options.setWidth(1000);
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new Yaml(options).dump(root, writer);
            }
        } catch (IOException failure) {
            logger.warning("Could not save config.yml: " + failure.getMessage());
        }
    }

    public Object raw(String path) {
        Object current = root;
        for (String segment : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) return null;
            current = map.get(segment);
            if (current == null) return null;
        }
        return current;
    }

    public String getString(String path) {
        return getString(path, "");
    }

    public String getString(String path, String fallback) {
        Object value = raw(path);
        return value == null ? fallback : String.valueOf(value);
    }

    public boolean getBoolean(String path, boolean fallback) {
        Object value = raw(path);
        if (value instanceof Boolean bool) return bool;
        if (value instanceof String text) return Boolean.parseBoolean(text.trim());
        return fallback;
    }

    public int getInt(String path, int fallback) {
        Object value = raw(path);
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public double getDouble(String path, double fallback) {
        Object value = raw(path);
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public List<String> getStringList(String path) {
        Object value = raw(path);
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                result.add(item == null ? "" : String.valueOf(item));
            }
        }
        return result;
    }

    public List<Map<String, Object>> getMapList(String path) {
        Object value = raw(path);
        List<Map<String, Object>> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        copy.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                    result.add(copy);
                }
            }
        }
        return result;
    }

    public synchronized boolean contains(String path) {
        return raw(path) != null;
    }

    @SuppressWarnings("unchecked")
    public synchronized void set(String path, Object value) {
        String[] segments = path.split("\\.");
        Map<String, Object> current = root;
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
        current.put(segments[segments.length - 1], deepCopy(value));
    }

    public Path file() {
        return file;
    }

    public int version() {
        return getInt("config-version", 0);
    }
}
