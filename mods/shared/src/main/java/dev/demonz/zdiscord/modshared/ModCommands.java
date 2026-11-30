package dev.demonz.zdiscord.modshared;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.demonz.zdiscord.modcore.ModRuntime;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;

import java.util.List;
import java.util.UUID;

public final class ModCommands {

    private static final PermissionProviderCheck<CommandSourceStack> ADMIN =
            new PermissionProviderCheck<>(new PermissionCheck.Require(
                    new Permission.HasCommandLevel(PermissionLevel.byId(2))));

    private final ModRuntime runtime;

    public ModCommands(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = buildRoot("zdiscord");
        var registered = dispatcher.register(root);
        dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("zd").redirect(registered));

        dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("link")
                .executes(ctx -> handleLink(ctx.getSource())));

        dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("discord")
                .executes(ctx -> {
                    String invite = runtime.config().getString("misc.invite-link", "https://discord.gg/yourserver");
                    sendLines(ctx.getSource(), List.of(runtime.messages().get("discord-link", "%link%", invite)));
                    return 1;
                }));

        var scNode = dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("sc")
                .requires(ADMIN)
                .executes(ctx -> handleStaffChatToggle(ctx.getSource()))
                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("message", VersionCompat.greedyString())
                        .executes(ctx -> handleStaffChatSend(ctx.getSource(),
                                VersionCompat.getString(ctx, "message")))));
        dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("staffchat")
                .requires(ADMIN)
                .redirect(scNode));

        dispatcher.register(LiteralArgumentBuilder.<CommandSourceStack>literal("confess")
                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("message", VersionCompat.greedyString())
                        .executes(ctx -> {
                            ServerPlayer player = player(ctx.getSource());
                            if (player == null) {
                                sendLines(ctx.getSource(), List.of(runtime.messages().get("player-only")));
                                return 0;
                            }
                            runtime.confessions().postFromMinecraft(player.getUUID(),
                                    VersionCompat.getString(ctx, "message"));
                            return 1;
                        })));
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildRoot(String name) {
        return LiteralArgumentBuilder.<CommandSourceStack>literal(name)
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("status")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), runtime.statusLines());
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("diagnostics")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), runtime.diagnosticsLines());
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("dump")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), List.of(runtime.writeDump()));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("reload")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            runtime.reloadAll();
                            sendLines(ctx.getSource(), List.of(runtime.messages().get("reload-success")));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("link")
                        .executes(ctx -> handleLink(ctx.getSource())))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("unlink")
                        .executes(ctx -> {
                            ServerPlayer player = player(ctx.getSource());
                            if (player == null) {
                                sendLines(ctx.getSource(), List.of(runtime.messages().get("player-only")));
                                return 0;
                            }
                            boolean unlinked = runtime.unlinkPlayer(player.getUUID());
                            sendLines(ctx.getSource(), List.of(unlinked
                                    ? "\u00a7bZDiscord \u00a78> \u00a7aYour account has been unlinked from Discord."
                                    : "\u00a7bZDiscord \u00a78> \u00a77Your account is not linked to Discord."));
                            return 1;
                        })
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("player", VersionCompat.word())
                                .requires(ADMIN)
                                .executes(ctx -> {
                                    String targetName = VersionCompat.getString(ctx, "player");
                                    UUID target = runtime.resolveUuid(targetName);
                                    if (target == null || !runtime.unlinkPlayer(target)) {
                                        sendLines(ctx.getSource(), List.of("\u00a7bZDiscord \u00a78> \u00a77"
                                                + targetName + " is not linked to a Discord account."));
                                        return 0;
                                    }
                                    sendLines(ctx.getSource(), List.of("\u00a7bZDiscord \u00a78> \u00a7aUnlinked "
                                            + targetName + " from Discord."));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("embed")
                        .requires(ADMIN)
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("title", VersionCompat.string())
                                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("description", VersionCompat.greedyString())
                                        .executes(ctx -> {
                                            sendLines(ctx.getSource(), List.of(runtime.sendCustomEmbed(
                                                    VersionCompat.getString(ctx, "title"),
                                                    stripOuterQuotes(VersionCompat.getString(ctx, "description")))));
                                            return 1;
                                        }))))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("ticket")
                        .executes(ctx -> handleTicket(ctx.getSource(), "Support"))
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("subject", VersionCompat.greedyString())
                                .executes(ctx -> handleTicket(ctx.getSource(),
                                        VersionCompat.getString(ctx, "subject")))))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("panel")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), List.of(runtime.postTicketPanelFromCommand()));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("lockdown")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), List.of(runtime.antiRaid().toggleLockdown()));
                            return 1;
                        }))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("update")
                        .requires(ADMIN)
                        .executes(ctx -> handleUpdateCheck(ctx.getSource()))
                        .then(LiteralArgumentBuilder.<CommandSourceStack>literal("check")
                                .executes(ctx -> handleUpdateCheck(ctx.getSource())))
                        .then(LiteralArgumentBuilder.<CommandSourceStack>literal("dismiss")
                                .executes(ctx -> {
                                    ServerPlayer player = player(ctx.getSource());
                                    if (player != null) runtime.dismissUpdate(player.getUUID());
                                    sendLines(ctx.getSource(),
                                            List.of("\u00a7bZDiscord \u00a78> \u00a77Update notices dismissed for this session."));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("halloween")
                        .executes(ctx -> {
                            ServerPlayer p = player(ctx.getSource());
                            sendLines(ctx.getSource(), runtime.halloween().commandLines(p == null ? null : p.getUUID(), "status"));
                            return 1;
                        })
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("arg", VersionCompat.word())
                                .executes(ctx -> {
                                    ServerPlayer p = player(ctx.getSource());
                                    sendLines(ctx.getSource(), runtime.halloween().commandLines(
                                            p == null ? null : p.getUUID(), VersionCompat.getString(ctx, "arg")));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("winter")
                        .executes(ctx -> {
                            ServerPlayer p = player(ctx.getSource());
                            sendLines(ctx.getSource(), runtime.winter().commandLines(p == null ? null : p.getUUID(), "status"));
                            return 1;
                        })
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("arg", VersionCompat.word())
                                .executes(ctx -> {
                                    ServerPlayer p = player(ctx.getSource());
                                    sendLines(ctx.getSource(), runtime.winter().commandLines(
                                            p == null ? null : p.getUUID(), VersionCompat.getString(ctx, "arg")));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("festivals")
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), runtime.festivalLines(null));
                            return 1;
                        })
                        .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("festival", VersionCompat.word())
                                .executes(ctx -> {
                                    sendLines(ctx.getSource(), runtime.festivalLines(
                                            VersionCompat.getString(ctx, "festival")));
                                    return 1;
                                })))
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("roles")
                        .requires(ADMIN)
                        .executes(ctx -> {
                            sendLines(ctx.getSource(), runtime.roleLines("status", null));
                            return 1;
                        })
                        .then(LiteralArgumentBuilder.<CommandSourceStack>literal("status")
                                .executes(ctx -> {
                                    sendLines(ctx.getSource(), runtime.roleLines("status", null));
                                    return 1;
                                }))
                        .then(LiteralArgumentBuilder.<CommandSourceStack>literal("list")
                                .executes(ctx -> {
                                    sendLines(ctx.getSource(), runtime.roleLines("list", null));
                                    return 1;
                                }))
                        .then(LiteralArgumentBuilder.<CommandSourceStack>literal("sync")
                                .executes(ctx -> {
                                    sendLines(ctx.getSource(), runtime.roleLines("sync", null));
                                    return 1;
                                })
                                .then(RequiredArgumentBuilder.<CommandSourceStack, String>argument("player", VersionCompat.word())
                                        .executes(ctx -> {
                                            sendLines(ctx.getSource(), runtime.roleLines("sync",
                                                    VersionCompat.getString(ctx, "player")));
                                            return 1;
                                        }))));
    }

    private int handleLink(CommandSourceStack source) {
        ServerPlayer player = player(source);
        if (player == null) {
            sendLines(source, List.of(runtime.messages().get("player-only")));
            return 0;
        }
        sendLines(source, List.of(runtime.linkCodeMessage(player.getUUID())));
        return 1;
    }

    private int handleTicket(CommandSourceStack source, String subject) {
        ServerPlayer player = player(source);
        if (player == null) {
            sendLines(source, List.of(runtime.messages().get("player-only")));
            return 0;
        }
        runtime.tickets().createTicketFromMC(player.getUUID(), player.getName().getString(), subject);
        return 1;
    }

    private int handleStaffChatToggle(CommandSourceStack source) {
        ServerPlayer player = player(source);
        if (player == null) {
            sendLines(source, List.of(runtime.messages().get("player-only")));
            return 0;
        }
        boolean enabled = runtime.staffChat().toggle(player.getUUID());
        sendLines(source, List.of(enabled
                ? "\u00a73[SC] \u00a7aStaff chat enabled."
                : "\u00a73[SC] \u00a77Staff chat disabled."));
        return 1;
    }

    private int handleStaffChatSend(CommandSourceStack source, String message) {
        ServerPlayer player = player(source);
        String name = player == null ? "Console" : player.getName().getString();
        UUID id = player == null ? null : player.getUUID();
        runtime.staffChat().sendFromMinecraft(id, name, message);
        return 1;
    }

    private int handleUpdateCheck(CommandSourceStack source) {
        runtime.runAsync(() -> sendLines(source, List.of(runtime.manualUpdateCheck())));
        sendLines(source, List.of("\u00a7bZDiscord \u00a78> \u00a77Checking DemonZ and Modrinth for updates..."));
        return 1;
    }

    private static ServerPlayer player(CommandSourceStack source) {
        return source != null && source.getEntity() instanceof ServerPlayer player ? player : null;
    }

    private static String stripOuterQuotes(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static void sendLines(CommandSourceStack source, List<String> lines) {
        for (String line : lines) {
            source.sendSystemMessage(TextUtil.parseLegacy(line));
        }
    }
}
