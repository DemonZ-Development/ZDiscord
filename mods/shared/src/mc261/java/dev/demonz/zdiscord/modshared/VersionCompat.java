package dev.demonz.zdiscord.modshared;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;

public final class VersionCompat {

    private static volatile Method titleAccessor;

    private VersionCompat() {
    }

    public static ArgumentType<String> word() {
        return StringArgumentType.word();
    }

    public static ArgumentType<String> string() {
        return StringArgumentType.string();
    }

    public static ArgumentType<String> greedyString() {
        return StringArgumentType.greedyString();
    }

    public static String getString(CommandContext<?> context, String name) {
        return StringArgumentType.getString(context, name);
    }

    public static String displayTitle(DisplayInfo display) {
        if (display == null) return "";
        try {
            Method accessor = titleAccessor;
            if (accessor == null) {
                try {
                    accessor = DisplayInfo.class.getMethod("title");
                } catch (NoSuchMethodException missing) {
                    accessor = DisplayInfo.class.getMethod("getTitle");
                }
                titleAccessor = accessor;
            }
            Object result = accessor.invoke(display);
            return result instanceof Component component ? component.getString() : "";
        } catch (ReflectiveOperationException ignored) {
            return "";
        }
    }
}
