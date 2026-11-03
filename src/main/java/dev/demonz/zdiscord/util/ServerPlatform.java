package dev.demonz.zdiscord.util;

import org.bukkit.Bukkit;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ServerPlatform {

    public static final int MIN_JAVA_MAJOR = 25;
    public static final int MIN_MINECRAFT_MINOR = 1;
    public static final int MAX_MINECRAFT_MINOR = 4;

    private static final Pattern VERSION_PATTERN = Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?");
    private static final Pattern JAVA_MAJOR_PATTERN = Pattern.compile("(?:1\\.)?(\\d+)");

    private final String software;
    private final String minecraftVersion;
    private final String bukkitVersion;
    private final int javaMajor;
    private final Set<String> modLoaders;
    private final boolean hybrid;
    private final ModLoaderRuntime modLoaderRuntime;

    public ServerPlatform(String software, String minecraftVersion, String bukkitVersion,
                          int javaMajor, Set<String> modLoaders, boolean hybrid) {
        this(software, minecraftVersion, bukkitVersion, javaMajor, modLoaders, hybrid,
                ModLoaderRuntime.empty());
    }

    public ServerPlatform(String software, String minecraftVersion, String bukkitVersion,
                          int javaMajor, Set<String> modLoaders, boolean hybrid,
                          ModLoaderRuntime modLoaderRuntime) {
        this.software = software == null || software.isBlank() ? "Bukkit" : software;
        this.minecraftVersion = minecraftVersion == null || minecraftVersion.isBlank()
                ? "unknown" : minecraftVersion;
        this.bukkitVersion = bukkitVersion == null || bukkitVersion.isBlank()
                ? "unknown" : bukkitVersion;
        this.javaMajor = javaMajor;
        this.modLoaders = Collections.unmodifiableSet(new LinkedHashSet<>(
                modLoaders == null ? Set.of() : modLoaders));
        this.hybrid = hybrid;
        this.modLoaderRuntime = modLoaderRuntime == null ? ModLoaderRuntime.empty() : modLoaderRuntime;
    }

    public String software() { return software; }
    public String minecraftVersion() { return minecraftVersion; }
    public String bukkitVersion() { return bukkitVersion; }
    public int javaMajor() { return javaMajor; }
    public Set<String> modLoaders() { return modLoaders; }
    public boolean hybrid() { return hybrid; }
    public ModLoaderRuntime modLoaderRuntime() { return modLoaderRuntime; }
    public java.util.Map<String, String> loaderVersions() { return modLoaderRuntime.details(); }
    public Set<String> loadedMods() { return modLoaderRuntime.loadedMods(); }
    public boolean isModLoaded(String modId) { return modLoaderRuntime.isModLoaded(modId); }
    public String loaderVersion(String loaderName) { return modLoaderRuntime.loaderVersion(loaderName); }

    public boolean javaSupported() {
        return javaMajor >= MIN_JAVA_MAJOR;
    }

    public boolean minecraftSupported() {
        return isSupportedMinecraft(minecraftVersion);
    }

    public String loaderSummary() {
        if (modLoaderRuntime.hasDetails()) return modLoaderRuntime.summary();
        return modLoaders.isEmpty() ? "none" : String.join(", ", modLoaders);
    }

    public static ServerPlatform detect() {
        return detect(
                safeServerName(),
                safeBukkitVersion(),
                safeMinecraftVersion(),
                System.getProperty("java.version", ""),
                ServerPlatform::classPresent);
    }

    public static ServerPlatform detect(String serverName, String bukkitVersion,
                                        String minecraftVersion, String javaVersion,
                                        Predicate<String> classPresent) {
        String name = serverName == null ? "" : serverName.trim();
        String bukkit = bukkitVersion == null ? "" : bukkitVersion.trim();
        String combined = (name + " " + bukkit).toLowerCase(Locale.ROOT);
        Predicate<String> present = classPresent == null ? ignored -> false : classPresent;

        Set<String> loaders = new LinkedHashSet<>();
        if (present.test("net.fabricmc.loader.api.FabricLoader")
                || present.test("net.fabricmc.loader.impl.FabricLoaderImpl")
                || present.test("net.fabricmc.api.ModInitializer")) loaders.add("Fabric");
        if (present.test("org.quiltmc.loader.api.QuiltLoader")
                || present.test("org.quiltmc.loader.impl.QuiltLoaderImpl")) loaders.add("Quilt");
        if (present.test("net.neoforged.fml.loading.FMLPaths")
                || present.test("net.neoforged.fml.ModList")
                || present.test("net.neoforged.fml.loading.FMLLoader")
                || present.test("net.neoforged.fml.common.Mod")) loaders.add("NeoForge");
        if (present.test("net.minecraftforge.fml.loading.FMLPaths")
                || present.test("net.minecraftforge.fml.ModList")
                || present.test("net.minecraftforge.fml.loading.FMLLoader")
                || present.test("net.minecraftforge.common.MinecraftForge")) loaders.add("Forge");

        String software;
        boolean hybrid = false;
        if (present.test("io.papermc.paper.threadedregions.RegionizedServer") || combined.contains("folia")) {
            software = "Folia";
        } else if (combined.contains("purpur")) {
            software = "Purpur";
        } else if (combined.contains("youer")) {
            software = "Youer";
            hybrid = true;
            if (!loaders.contains("NeoForge")) loaders.add("NeoForge");
        } else if (combined.contains("cardboard")) {
            software = "Cardboard";
            hybrid = true;
            if (!loaders.contains("Fabric")) loaders.add("Fabric");
        } else if (combined.contains("mohist")) {
            software = "Mohist";
            hybrid = true;
            if (loaders.isEmpty()) loaders.add("Forge");
        } else if (combined.contains("arclight")) {
            software = "Arclight";
            hybrid = true;
            if (loaders.isEmpty()) loaders.add("Forge");
        } else if (combined.contains("magma")) {
            software = "Magma";
            hybrid = true;
            if (loaders.isEmpty()) loaders.add("Forge");
        } else if (combined.contains("paper") || present.test("io.papermc.paper.event.player.AsyncChatEvent")) {
            software = "Paper";
        } else if (combined.contains("spigot")) {
            software = "Spigot";
        } else if (combined.contains("craftbukkit") || combined.contains("bukkit")) {
            software = "Bukkit";
        } else {
            software = name.isBlank() ? "Paper" : name;
        }

        if (software.equals("Paper") || software.equals("Folia") || software.equals("Purpur")
                || software.equals("Spigot") || software.equals("Bukkit")) {
            if (!loaders.isEmpty()) hybrid = true;
        }

        String minecraft = normalizeMinecraftVersion(
                minecraftVersion != null && !minecraftVersion.isBlank()
                        ? minecraftVersion : minecraftVersion(bukkit, name));
        ModLoaderRuntime runtime = ModLoaderRuntime.detect(loaders, present);
        return new ServerPlatform(software, minecraft, bukkit,
                parseJavaMajor(javaVersion), loaders, hybrid, runtime);
    }

    public static boolean isSupportedMinecraft(String version) {
        int[] parsed = parseVersion(version);
        if (parsed == null) return false;
        return parsed[0] == 26 && parsed[1] >= MIN_MINECRAFT_MINOR && parsed[1] <= MAX_MINECRAFT_MINOR;
    }

    public static String normalizeMinecraftVersion(String version) {
        if (version == null) return "unknown";
        String trimmed = version.trim();
        if (trimmed.isEmpty()) return "unknown";
        int dash = trimmed.indexOf('-');
        if (dash > 0) trimmed = trimmed.substring(0, dash);
        return trimmed;
    }

    public static int parseJavaMajor(String version) {
        if (version == null) return 0;
        Matcher matcher = JAVA_MAJOR_PATTERN.matcher(version.trim());
        if (!matcher.find()) return 0;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException overflow) {
            return 0;
        }
    }

    static int[] parseVersion(String version) {
        if (version == null) return null;
        Matcher matcher = VERSION_PATTERN.matcher(version);
        if (!matcher.find()) return null;
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
            return new int[]{major, minor};
        } catch (NumberFormatException overflow) {
            return null;
        }
    }

    private static String minecraftVersion(String bukkitVersion, String serverName) {
        String[] candidates = {bukkitVersion, serverName};
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) continue;
            Matcher matcher = Pattern.compile("(\\d+\\.\\d+(?:\\.\\d+)?)").matcher(candidate);
            if (matcher.find()) return normalizeMinecraftVersion(matcher.group(1));
        }
        return "unknown";
    }

    private static String safeServerName() {
        try {
            return Bukkit.getName();
        } catch (Throwable ignored) {
            return "Bukkit";
        }
    }

    private static String safeBukkitVersion() {
        try {
            return Bukkit.getBukkitVersion();
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String safeMinecraftVersion() {
        try {
            return Bukkit.getMinecraftVersion();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
