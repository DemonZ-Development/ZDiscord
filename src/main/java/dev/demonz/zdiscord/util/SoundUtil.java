package dev.demonz.zdiscord.util;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;

import java.util.Locale;

public final class SoundUtil {

    private SoundUtil() {
    }

    public static Sound resolve(String configured, Sound fallback) {
        if (configured == null || configured.isBlank()) return fallback;
        String normalized = normalize(configured);
        try {
            for (Sound candidate : Registry.SOUND_EVENT) {
                if (candidate == null) continue;
                NamespacedKey key = candidate.getKey();
                if (key != null && normalize(key.getKey()).equals(normalized)) {
                    return candidate;
                }
            }
        } catch (Throwable ignored) {
            return fallback;
        }
        return fallback;
    }

    public static String normalize(String value) {
        if (value == null) return "";
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        int separator = trimmed.indexOf(':');
        if (separator >= 0) trimmed = trimmed.substring(separator + 1);
        return trimmed.replace('.', '_');
    }
}
