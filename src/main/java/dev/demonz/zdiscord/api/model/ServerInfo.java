package dev.demonz.zdiscord.api.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ServerInfo {

    private final String software;
    private final String minecraftVersion;
    private final String bukkitVersion;
    private final int javaMajor;
    private final Set<String> modLoaders;
    private final boolean hybrid;
    private final boolean minecraftSupported;
    private final boolean javaSupported;
    private final Map<String, String> loaderVersions;
    private final Set<String> loadedMods;

    public ServerInfo(String software, String minecraftVersion, String bukkitVersion,
                      int javaMajor, Set<String> modLoaders, boolean hybrid,
                      boolean minecraftSupported, boolean javaSupported) {
        this(software, minecraftVersion, bukkitVersion, javaMajor, modLoaders, hybrid,
                minecraftSupported, javaSupported, Map.of(), Set.of());
    }

    public ServerInfo(String software, String minecraftVersion, String bukkitVersion,
                      int javaMajor, Set<String> modLoaders, boolean hybrid,
                      boolean minecraftSupported, boolean javaSupported,
                      Map<String, String> loaderVersions, Set<String> loadedMods) {
        this.software = software;
        this.minecraftVersion = minecraftVersion;
        this.bukkitVersion = bukkitVersion;
        this.javaMajor = javaMajor;
        this.modLoaders = Collections.unmodifiableSet(new LinkedHashSet<>(
                modLoaders == null ? Set.of() : modLoaders));
        this.hybrid = hybrid;
        this.minecraftSupported = minecraftSupported;
        this.javaSupported = javaSupported;
        this.loaderVersions = Collections.unmodifiableMap(new LinkedHashMap<>(
                loaderVersions == null ? Map.of() : loaderVersions));
        Set<String> normalized = new LinkedHashSet<>();
        if (loadedMods != null) {
            for (String mod : loadedMods) {
                if (mod != null && !mod.isBlank()) normalized.add(mod.toLowerCase(Locale.ROOT));
            }
        }
        this.loadedMods = Collections.unmodifiableSet(normalized);
    }

    public String getSoftware() { return software; }
    public String getMinecraftVersion() { return minecraftVersion; }
    public String getBukkitVersion() { return bukkitVersion; }
    public int getJavaMajor() { return javaMajor; }
    public Set<String> getModLoaders() { return modLoaders; }
    public boolean isHybrid() { return hybrid; }
    public boolean isMinecraftSupported() { return minecraftSupported; }
    public boolean isJavaSupported() { return javaSupported; }
    public Map<String, String> getLoaderVersions() { return loaderVersions; }
    public Set<String> getLoadedMods() { return loadedMods; }

    public boolean isModLoaded(String modId) {
        return modId != null && loadedMods.contains(modId.trim().toLowerCase(Locale.ROOT));
    }

    public String getLoaderSummary() {
        return modLoaders.isEmpty() ? "none" : String.join(", ", modLoaders);
    }
}
