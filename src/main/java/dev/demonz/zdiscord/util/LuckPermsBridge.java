package dev.demonz.zdiscord.util;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class LuckPermsBridge {

    private static final Pattern GROUP_PATTERN = Pattern.compile("^[A-Za-z0-9._-]+$");

    private LuckPermsBridge() {
    }

    public static boolean available() {
        try {
            Class.forName("net.luckperms.api.LuckPermsProvider");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean validGroup(String group) {
        return group != null && GROUP_PATTERN.matcher(group.trim()).matches();
    }

    public static String groupCommand(UUID playerId, String group, boolean add) {
        if (playerId == null || !validGroup(group)) return null;
        String normalized = group.trim();
        return "lp user " + playerId + " parent " + (add ? "add" : "remove") + " " + normalized;
    }

    public static Set<String> groups(UUID playerId) {
        if (playerId == null) return null;
        try {
            Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider");
            Object luckPerms = providerClass.getMethod("get").invoke(null);
            if (luckPerms == null) return null;
            Object userManager = method(luckPerms, "getUserManager");
            if (userManager == null) return null;
            Method getUser = userManager.getClass().getMethod("getUser", UUID.class);
            Object user = getUser.invoke(userManager, playerId);
            if (user == null) return null;
            Set<String> groups = new LinkedHashSet<>();
            String primary = primaryGroup(user);
            if (primary != null && !primary.isBlank()) groups.add(primary.trim());
            Object nodes = method(user, "getNodes");
            if (nodes instanceof Iterable<?> iterable) {
                for (Object node : iterable) {
                    String group = groupName(node);
                    if (group != null && !group.isBlank()) groups.add(group.trim());
                }
            }
            return groups;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String primaryGroup(Object user) {
        Object direct = method(user, "getPrimaryGroup");
        if (direct instanceof String value && !value.isBlank()) return value;
        try {
            Object cached = method(user, "getCachedData");
            if (cached == null) return null;
            Object metaData = method(cached, "getMetaData");
            if (metaData == null) return null;
            Object value = method(metaData, "getPrimaryGroup");
            return value == null ? null : value.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String groupName(Object node) {
        if (node == null) return null;
        String direct = publicMethodString(node, "getGroupName");
        if (direct != null) return direct;
        String key = publicMethodString(node, "getKey");
        if (key != null && key.startsWith("group.") && key.length() > 6 && !key.contains(" ")) {
            return key.substring(6);
        }
        return null;
    }

    private static String publicMethodString(Object target, String name) {
        for (Class<?> type : allTypes(target.getClass())) {
            if (!Modifier.isPublic(type.getModifiers())) continue;
            try {
                Method method = type.getMethod(name);
                if (method.getParameterCount() != 0) continue;
                Object value = method.invoke(target);
                if (value instanceof String text) return text;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Set<Class<?>> allTypes(Class<?> start) {
        Set<Class<?>> types = new LinkedHashSet<>();
        collectTypes(start, types);
        return types;
    }

    private static void collectTypes(Class<?> type, Set<Class<?>> types) {
        if (type == null || type == Object.class || !types.add(type)) return;
        for (Class<?> iface : type.getInterfaces()) collectTypes(iface, types);
        collectTypes(type.getSuperclass(), types);
    }

    private static Object method(Object target, String name) {
        if (target == null) return null;
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
