package dev.demonz.zdiscord.modshared;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.commands.arguments.StringArgument;

public final class VersionCompat {

    private VersionCompat() {
    }

    public static ArgumentType<String> word() {
        return StringArgument.word();
    }

    public static ArgumentType<String> string() {
        return StringArgument.string();
    }

    public static ArgumentType<String> greedyString() {
        return StringArgument.greedyString();
    }

    public static String getString(CommandContext<?> context, String name) {
        return StringArgument.getString(context, name);
    }

    public static String displayTitle(DisplayInfo display) {
        return display == null ? "" : display.title().getString();
    }
}
