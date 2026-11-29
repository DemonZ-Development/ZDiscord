package dev.demonz.zdiscord.modshared;

import dev.demonz.zdiscord.modcore.ModColorUtil;
import dev.demonz.zdiscord.modcore.ModServerAdapter;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

public final class TextUtil {

    private TextUtil() {
    }

    public static Component parseLegacy(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        MutableComponent result = Component.empty();
        StringBuilder current = new StringBuilder();
        List<ChatFormatting> formats = new ArrayList<>();
        TextColor activeColor = null;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 13 < text.length() && text.charAt(i + 1) == 'x') {
                boolean hex = true;
                StringBuilder hexText = new StringBuilder("#");
                for (int j = 0; j < 6; j++) {
                    if (text.charAt(i + 2 + j * 2) != '§') {
                        hex = false;
                        break;
                    }
                    hexText.append(text.charAt(i + 3 + j * 2));
                }
                if (hex) {
                    flush(result, current, formats, activeColor);
                    activeColor = TextColor.parseColor(hexText.toString()).result().orElse(null);
                    formats.clear();
                    i += 13;
                    continue;
                }
            }
            if (c == '§' && i + 1 < text.length()) {
                char code = text.charAt(i + 1);
                ChatFormatting format = ChatFormatting.getByCode(code);
                if (format != null) {
                    flush(result, current, formats, activeColor);
                    if ("0123456789abcdef".indexOf(Character.toLowerCase(code)) >= 0
                            || format == ChatFormatting.RESET) {
                        formats.clear();
                        activeColor = null;
                    }
                    formats.add(format);
                    i++;
                } else {
                    current.append(c);
                }
            } else {
                current.append(c);
            }
        }
        flush(result, current, formats, activeColor);
        return result;
    }

    public static Component parseClickable(String legacyMessage, List<ModServerAdapter.ClickableLink> links) {
        MutableComponent root = Component.empty().append(parseLegacy(legacyMessage));
        if (links == null || links.isEmpty()) return root;
        for (ModServerAdapter.ClickableLink link : links) {
            if (link == null || link.label() == null || link.label().isBlank()) continue;
            MutableComponent part = Component.empty().append(parseLegacy(link.label()));
            if (link.url() != null && ModColorUtil.isWebUrl(link.url())) {
                part = part.withStyle(style -> style.withClickEvent(new ClickEvent.OpenUrl(URI.create(link.url()))));
            } else if (link.runCommand() != null && !link.runCommand().isBlank()) {
                part = part.withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(link.runCommand())));
            } else {
                continue;
            }
            root.append(Component.literal(" "));
            root.append(part);
        }
        return root;
    }

    private static void flush(MutableComponent result, StringBuilder current,
                              List<ChatFormatting> formats, TextColor activeColor) {
        if (current.length() == 0) return;
        MutableComponent part = Component.literal(current.toString())
                .withStyle(formats.toArray(new ChatFormatting[0]));
        if (activeColor != null) {
            part.setStyle(part.getStyle().withColor(activeColor));
        }
        result.append(part);
        current.setLength(0);
    }
}
