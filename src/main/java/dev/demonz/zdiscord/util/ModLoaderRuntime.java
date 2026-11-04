package dev.demonz.zdiscord.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public final class ModLoaderRuntime {

    private final Map<String, String> details;
    private final Set<String> loadedMods;

    public ModLoaderRuntime(Map<String, String> details, Set<String> loadedMods) {
        this.details = Collections.unmodifiableMap(new LinkedHashMap<>(
                details == null ? Map.of() : details));
        Set<String> normalized = new LinkedHashSet<>();
        if (loadedMods != null) {
            for (String mod : loadedMods) {
                if (mod != null && !mod.isBlank()) normalized.add(mod.toLowerCase(Locale.ROOT));
            }
        }
        this.loadedMods = Collections.unmodifiableSet(normalized);
    }

    public static ModLoaderRuntime empty() {
        return new ModLoaderRuntime(Map.of(), Set.of());
    }

    public static ModLoaderRuntime detect(Set<String> loaders, Predicate<String> classPresent) {
        if (loaders == null || loaders.isEmpty()) return empty();
        Map<String, String> details = new LinkedHashMap<>();
        Set<String> mods = new LinkedHashSet<>();
        if (loaders.contains("Fabric")) {
            probeFabric(details, mods);
        }
        if (loaders.contains("Quilt")) {
            probeQuilt(details, mods);
        }
        if (loaders.contains("NeoForge")) {
            probeModList("net.neoforged.fml.ModList", "NeoForge", details, mods);
        }
        if (loaders.contains("Forge")) {
            probeModList("net.minecraftforge.fml.ModList", "Forge", details, mods);
        }
        for (String loader : loaders) {
            if (loader != null && !loader.isBlank() && !details.containsKey(loader)) {
                details.put(loader, "unknown");
            }
        }
        return new ModLoaderRuntime(details, mods);
    }

    public Map<String, String> details() {
        return details;
    }

    public Set<String> loadedMods() {
        return loadedMods;
    }

    public String loaderVersion(String loaderName) {
        return loaderName == null ? null : details.get(loaderName);
    }

    public boolean isModLoaded(String modId) {
        return modId != null && loadedMods.contains(modId.trim().toLowerCase(Locale.ROOT));
    }

    public boolean hasDetails() {
        return !details.isEmpty();
    }

    public String summary() {
        if (details.isEmpty()) return "none";
        return details.entrySet().stream()
                .map(entry -> "unknown".equals(entry.getValue())
                        ? entry.getKey()
                        : entry.getKey() + " " + entry.getValue())
                .collect(Collectors.joining(", "));
    }

    static String format(String version, int modCount) {
        boolean hasVersion = version != null && !version.isBlank();
        if (!hasVersion && modCount <= 0) return "unknown";
        if (!hasVersion) return modCount + (modCount == 1 ? " mod" : " mods");
        if (modCount <= 0) return version;
        return version + " (" + modCount + (modCount == 1 ? " mod)" : " mods)");
    }

    private static void probeFabric(Map<String, String> details, Set<String> mods) {
        try {
            Class<?> loaderClass = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = loaderClass.getMethod("getInstance").invoke(null);
            int count = collectMods(loaderClass, loader, mods);
            String version = containerVersion(loaderClass, loader, "fabricloader");
            details.put("Fabric", format(version, count));
        } catch (Throwable ignored) {
        }
    }

    private static void probeQuilt(Map<String, String> details, Set<String> mods) {
        try {
            Class<?> loaderClass = Class.forName("org.quiltmc.loader.api.QuiltLoader");
            Object loader = loaderClass.getMethod("getInstance").invoke(null);
            int count = collectMods(loaderClass, loader, mods);
            String version = containerVersion(loaderClass, loader, "quilt_loader");
            details.put("Quilt", format(version, count));
        } catch (Throwable ignored) {
        }
    }

    private static int collectMods(Class<?> loaderClass, Object loader, Set<String> mods) {
        int count = 0;
        try {
            Object allMods = loaderClass.getMethod("getAllMods").invoke(loader);
            if (!(allMods instanceof Iterable<?> iterable)) return 0;
            for (Object container : iterable) {
                if (container == null) continue;
                Object metadata = invoke(container, "getMetadata");
                String id = string(invoke(metadata == null ? container : metadata, "getId"));
                if (id == null || id.isBlank()) continue;
                if (mods.add(id.toLowerCase(Locale.ROOT))) count++;
            }
        } catch (Throwable ignored) {
        }
        return count;
    }

    private static String containerVersion(Class<?> loaderClass, Object loader, String modId) {
        try {
            Object container = loaderClass.getMethod("getModContainer", String.class)
                    .invoke(loader, modId);
            if (container == null) return null;
            Object metadata = invoke(container, "getMetadata");
            Object version = invoke(metadata == null ? container : metadata, "getVersion");
            if (version == null) return null;
            Object friendly = invoke(version, "getFriendlyString");
            return friendly != null ? friendly.toString() : version.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void probeModList(String className, String loaderName,
                                     Map<String, String> details, Set<String> mods) {
        try {
            Class<?> modListClass = Class.forName(className);
            Object modList = null;
            try {
                modList = modListClass.getMethod("get").invoke(null);
            } catch (NoSuchMethodException ignored) {
            }
            Object allMods = modListClass.getMethod("getMods").invoke(modList);
            int count = 0;
            String version = null;
            if (allMods instanceof Iterable<?> iterable) {
                for (Object info : iterable) {
                    if (info == null) continue;
                    String id = string(invoke(info, "getModId"));
                    if (id == null || id.isBlank()) continue;
                    if (!mods.add(id.toLowerCase(Locale.ROOT))) continue;
                    count++;
                    if (loaderName.equalsIgnoreCase(id) || "neoforge".equalsIgnoreCase(id)
                            || "forge".equalsIgnoreCase(id)) {
                        String candidate = string(invoke(info, "getVersionString"));
                        if (candidate == null) candidate = string(invoke(info, "getVersion"));
                        if (candidate != null && !candidate.isBlank()) version = candidate;
                    }
                }
            }
            details.put(loaderName, format(version, count));
        } catch (Throwable ignored) {
        }
    }

    private static Object invoke(Object target, String method) {
        if (target == null) return null;
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }
}
