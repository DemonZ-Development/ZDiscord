package dev.demonz.zdiscord.modcore;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

public final class ModMessages {

    static final String DEFAULT_MESSAGES_RESOURCE = "/dev/demonz/zdiscord/defaults/messages.yml";

    private final Path file;
    private final Logger logger;
    private Map<String, Object> user = new LinkedHashMap<>();
    private Map<String, Object> defaults = new LinkedHashMap<>();

    public ModMessages(Path configRoot, Logger logger) {
        this.file = configRoot.resolve("zdiscord").resolve("messages.yml");
        this.logger = logger;
        reload();
    }

    public synchronized void reload() {
        defaults = bundled();
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file)) {
                try (InputStream in = ModMessages.class.getResourceAsStream(DEFAULT_MESSAGES_RESOURCE)) {
                    if (in != null) {
                        Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        logger.warning("Bundled default messages resource not found: "
                                + DEFAULT_MESSAGES_RESOURCE);
                    }
                }
            }
            if (Files.exists(file)) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    Map<String, Object> loaded = readMap(reader);
                    user = loaded == null ? new LinkedHashMap<>() : loaded;
                }
            }
        } catch (IOException failure) {
            logger.warning("Could not load messages.yml: " + failure.getMessage());
        }
    }

    private Map<String, Object> bundled() {
        try (InputStream in = ModMessages.class.getResourceAsStream(DEFAULT_MESSAGES_RESOURCE)) {
            if (in == null) {
                logger.warning("Bundled default messages resource not found: "
                        + DEFAULT_MESSAGES_RESOURCE);
                return new LinkedHashMap<>();
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                Map<String, Object> map = readMap(reader);
                return map == null ? new LinkedHashMap<>() : map;
            }
        } catch (IOException failure) {
            return new LinkedHashMap<>();
        }
    }

    private Map<String, Object> readMap(Reader reader) {
        Object parsed = new Yaml().load(reader);
        if (!(parsed instanceof Map<?, ?> map)) return null;
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private String raw(String key) {
        Object value = user.get(key);
        if (value == null) value = defaults.get(key);
        return value == null ? null : String.valueOf(value);
    }

    public String get(String key) {
        String msg = raw(key);
        if (msg == null) msg = "&cMissing message: " + key;
        String prefixRaw = raw("prefix");
        String prefix = prefixRaw == null ? "&bZDiscord &8> &7" : prefixRaw;
        return translateLegacy(msg.replace("%prefix%", prefix));
    }

    public String get(String key, String... replacements) {
        String msg = get(key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            if (replacements[i] == null || replacements[i + 1] == null) continue;
            msg = msg.replace(replacements[i], replacements[i + 1]);
        }
        return msg;
    }

    public String getRaw(String key) {
        String msg = raw(key);
        return translateLegacy(msg == null ? key : msg);
    }

    public static String translateLegacy(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length()) {
                if (text.charAt(i + 1) == '#' && i + 8 <= text.length()) {
                    String hex = text.substring(i + 2, i + 8);
                    if (hex.matches("[0-9A-Fa-f]{6}")) {
                        out.append('§').append('x');
                        for (char h : hex.toCharArray()) {
                            out.append('§').append(Character.toLowerCase(h));
                        }
                        i += 7;
                        continue;
                    }
                }
                char code = text.charAt(i + 1);
                if ("0123456789abcdefklmnor".indexOf(Character.toLowerCase(code)) >= 0) {
                    out.append('§').append(Character.toLowerCase(code));
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    public static String stripLegacy(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < text.length()) {
                char code = text.charAt(i + 1);
                if (code == 'x' && i + 13 < text.length()) {
                    i += 13;
                    continue;
                }
                if ("0123456789abcdefklmnorx".indexOf(Character.toLowerCase(code)) >= 0) {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
