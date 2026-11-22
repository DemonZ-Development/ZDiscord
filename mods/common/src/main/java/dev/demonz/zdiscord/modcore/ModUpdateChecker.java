package dev.demonz.zdiscord.modcore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ModUpdateChecker {

    private static final String PROJECT_SLUG = "zdiscord";
    private static final String DEMONZ_API_URL =
            "https://demonz.org/api/projects/" + PROJECT_SLUG + "/updates";
    private static final String MODRINTH_API_URL =
            "https://api.modrinth.com/v2/project/" + PROJECT_SLUG + "/version";
    private static final String PAGE_URL = "https://modrinth.com/project/" + PROJECT_SLUG;
    private static final String USER_AGENT = "DemonZ-Development/ZDiscord";
    private static final Pattern VERSION_TOKEN = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-(.+))?");

    private ModUpdateChecker() {
    }

    public static String pageUrl() {
        return PAGE_URL;
    }

    public static String fetchLatestSync() {
        return fetchLatestSync(null, null, null);
    }

    public static String fetchLatestSync(String currentVersion, String loader, String mcVersion) {
        return newest(fetchDemonzLatest(currentVersion, loader, mcVersion),
                fetchModrinthLatest(loader, mcVersion));
    }

    static String demonzUrl(String currentVersion, String loader, String mcVersion) {
        StringBuilder url = new StringBuilder(DEMONZ_API_URL);
        String sep = "?";
        if (currentVersion != null && !currentVersion.isBlank()) {
            url.append(sep).append("current_version=").append(encode(currentVersion.trim()));
            sep = "&";
        }
        String normalizedLoader = normalizeLoader(loader);
        if (normalizedLoader != null) {
            url.append(sep).append("platform=").append(encode(normalizedLoader));
            sep = "&";
        }
        if (mcVersion != null && !mcVersion.isBlank()) {
            url.append(sep).append("mc=").append(encode(mcVersion.trim()));
            sep = "&";
        }
        url.append(sep).append("channel=release");
        return url.toString();
    }

    static String modrinthUrl(String loader, String mcVersion) {
        StringBuilder url = new StringBuilder(MODRINTH_API_URL);
        String sep = "?";
        String normalizedLoader = normalizeLoader(loader);
        if (normalizedLoader != null) {
            url.append(sep).append("loaders=").append(encode("[\"" + normalizedLoader + "\"]"));
            sep = "&";
        }
        if (mcVersion != null && !mcVersion.isBlank()) {
            url.append(sep).append("game_versions=").append(encode("[\"" + mcVersion.trim() + "\"]"));
        }
        return url.toString();
    }

    private static String normalizeLoader(String loader) {
        if (loader == null || loader.isBlank()) return null;
        return loader.trim().toLowerCase(Locale.ROOT);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public static boolean isNewer(String candidate, String current) {
        if (candidate == null || current == null || candidate.equals(current)) return false;
        int[] c = parseVersion(candidate);
        int[] m = parseVersion(current);
        if (c == null || m == null) return false;
        for (int i = 0; i < 3; i++) {
            if (c[i] != m[i]) return c[i] > m[i];
        }
        return preRelease(candidate) == null && preRelease(current) != null;
    }

    public static String newest(String first, String second) {
        String a = first == null || first.isBlank() ? null : first.trim();
        String b = second == null || second.isBlank() ? null : second.trim();
        if (a == null) return b;
        if (b == null) return a;
        return isNewer(b, a) ? b : a;
    }

    static String parseDemonzLatest(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return null;
            JsonElement latest = parsed.getAsJsonObject().get("latest_version");
            return latest != null && latest.isJsonPrimitive() && !latest.getAsString().isBlank()
                    ? latest.getAsString().trim() : null;
        } catch (RuntimeException failure) {
            return null;
        }
    }

    static String parseModrinthLatest(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonArray()) return null;
            JsonArray versions = parsed.getAsJsonArray();
            if (versions.isEmpty()) return null;
            JsonElement first = versions.get(0);
            if (!first.isJsonObject()) return null;
            JsonObject entry = first.getAsJsonObject();
            JsonElement version = entry.get("version_number");
            return version != null && version.isJsonPrimitive() && !version.getAsString().isBlank()
                    ? version.getAsString().trim() : null;
        } catch (RuntimeException failure) {
            return null;
        }
    }

    private static int[] parseVersion(String version) {
        Matcher matcher = VERSION_TOKEN.matcher(version);
        if (!matcher.find()) return null;
        try {
            return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    matcher.group(3) != null ? Integer.parseInt(matcher.group(3)) : 0};
        } catch (NumberFormatException overflow) {
            return null;
        }
    }

    private static String preRelease(String version) {
        Matcher matcher = VERSION_TOKEN.matcher(version);
        if (!matcher.find()) return null;
        return matcher.group(4);
    }

    private static String fetchDemonzLatest(String currentVersion, String loader, String mcVersion) {
        String body = fetch(demonzUrl(currentVersion, loader, mcVersion));
        return body == null ? null : parseDemonzLatest(body);
    }

    private static String fetchModrinthLatest(String loader, String mcVersion) {
        String body = fetch(modrinthUrl(loader, mcVersion));
        return body == null ? null : parseModrinthLatest(body);
    }

    private static String fetch(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");
            connection.setConnectTimeout(5_000);
            connection.setReadTimeout(5_000);
            if (connection.getResponseCode() != 200) return null;
            try (InputStreamReader reader = new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder body = new StringBuilder();
                char[] buffer = new char[2048];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    body.append(buffer, 0, read);
                }
                return body.toString();
            }
        } catch (Exception failure) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
