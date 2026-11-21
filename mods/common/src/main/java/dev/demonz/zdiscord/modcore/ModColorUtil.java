package dev.demonz.zdiscord.modcore;

import java.awt.Color;
import java.net.URI;
import java.util.Locale;

public final class ModColorUtil {

    private ModColorUtil() {
    }

    public static Color parseHex(String hex) {
        return parseHex(hex, new Color(0x5865F2));
    }

    public static Color parseHex(String hex, Color fallback) {
        if (hex == null || hex.isBlank()) return fallback;
        String clean = hex.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (clean.length() != 6) return fallback;
        try {
            return new Color(Integer.parseInt(clean, 16));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public static int parseHexInt(String hex, int fallback) {
        return parseHex(hex, new Color(fallback)).getRGB() & 0xFFFFFF;
    }

    public static String toDiscordMarkdown(String text) {
        if (text == null) return "";
        return ModMessages.stripLegacy(text).trim();
    }

    public static boolean isWebUrl(String value) {
        if (value == null || value.isBlank()) return false;
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            return scheme != null
                    && ("https".equals(scheme.toLowerCase(Locale.ROOT))
                    || "http".equals(scheme.toLowerCase(Locale.ROOT)))
                    && uri.getHost() != null
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public static boolean isUsableSnowflake(String value) {
        return value != null && value.trim().matches("\\d{17,20}");
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) return "0m";
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    public static String formatTimestampRelative(long millis) {
        return millis <= 0 ? "unknown" : "<t:" + (millis / 1000L) + ":R>";
    }

    public static String limit(String value, int max) {
        if (value == null || value.length() <= max) return value;
        return max <= 3 ? value.substring(0, Math.max(0, max)) : value.substring(0, max - 3) + "...";
    }
}
