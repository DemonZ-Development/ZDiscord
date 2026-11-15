package dev.demonz.zdiscord.util;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.advancement.Advancement;

public final class PaperAdvancementTitle {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private PaperAdvancementTitle() { }

    public static String get(Advancement advancement) {
        var display = advancement.getDisplay();
        return display == null ? null : PLAIN.serialize(display.title());
    }
}
