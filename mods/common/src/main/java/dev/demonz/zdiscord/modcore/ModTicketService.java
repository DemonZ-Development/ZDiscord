package dev.demonz.zdiscord.modcore;

import dev.demonz.zdiscord.discord.TicketTranscriptService;
import dev.demonz.zdiscord.modules.TicketCounts;
import dev.demonz.zdiscord.modules.TicketState;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.channel.ChannelDeleteEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class ModTicketService {

    public static final String PANEL_BUTTON_ID = "zdiscord_create_ticket";
    public static final String PANEL_SELECT_ID = "zdiscord_ticket_category";
    public static final String OWNER_TOPIC_PREFIX = "zdticket:";

    public record TicketCategory(String id, String label, String description, String emoji, String colorHex) {
        public String displayLabel() {
            return emoji == null || emoji.isEmpty() ? label : emoji + " " + label;
        }
    }

    public record ClaimResult(String staffId, boolean newlyClaimed) {
    }

    private final ModRuntime runtime;
    private final TicketCounts counts = new TicketCounts();
    private final TicketState state;
    private final AtomicInteger counter = new AtomicInteger();
    private ScheduledFuture<?> expiryTask;
    private volatile boolean running;

    public ModTicketService(ModRuntime runtime) {
        this.runtime = runtime;
        this.state = new TicketState((channel, staff) ->
                runtime.storage().setData("ticket-claim-" + channel, staff));
    }

    public synchronized void start() {
        stopTask();
        if (!runtime.config().getBoolean("tickets.enabled", true)) {
            running = false;
            return;
        }
        running = true;
        counter.set(runtime.storage().getDataInt("ticket-counter", 0));
        Guild guild = runtime.bot().guild();
        if (guild != null) {
            for (TextChannel channel : guild.getTextChannels()) {
                String topic = channel.getTopic();
                if (topic == null || !topic.startsWith(OWNER_TOPIC_PREFIX)) continue;
                String stored = topic.substring(OWNER_TOPIC_PREFIX.length());
                Set<String> keys = new HashSet<>(List.of(stored.split(",")));
                keys.remove("");
                if (keys.size() == 1) keys = ownerKeys(keys.iterator().next(), null);
                counts.restore(channel.getId(), keys);
                long activity = TicketState.createdAt(channel.getId());
                if (channel.getLatestMessageId() != null) {
                    activity = Math.max(activity, TicketState.createdAt(channel.getLatestMessageId()));
                }
                state.restore(channel.getId(), activity,
                        runtime.storage().getData("ticket-claim-" + channel.getId()));
            }
        }
        expiryTask = runtime.scheduleAtFixedRate(this::closeInactiveTickets, 60L, 60L, TimeUnit.SECONDS);
    }

    public synchronized void reload() {
        start();
    }

    public synchronized void shutdown() {
        running = false;
        stopTask();
        runtime.storage().setData("ticket-counter", counter.get());
    }

    private void stopTask() {
        if (expiryTask != null) {
            expiryTask.cancel(false);
            expiryTask = null;
        }
    }

    public void onChannelDelete(ChannelDeleteEvent event) {
        counts.closed(event.getChannel().getId());
        state.remove(event.getChannel().getId());
    }

    public void onMessageReceived(MessageReceivedEvent event) {
        if (running && event.isFromGuild()) {
            state.touch(event.getChannel().getId(), event.getMessage().getTimeCreated().toInstant().toEpochMilli());
        }
    }

    public void closeInactiveTickets() {
        if (!running || !runtime.bot().isConnected()) return;
        double hours = runtime.config().getDouble("tickets.auto-close-hours", 48.0);
        for (String id : state.expired(System.currentTimeMillis(), hours)) {
            TextChannel channel = runtime.bot().channelById(id);
            if (channel == null) continue;
            if (channel.getLatestMessageId() != null) {
                state.touch(id, TicketState.createdAt(channel.getLatestMessageId()));
            }
            if (!state.beginExpiry(id, System.currentTimeMillis(), hours, () -> counts.beginClose(id))) {
                continue;
            }
            deleteClosingTicket(channel, "Ticket inactive for " + hours + " hours");
        }
    }

    public void createTicketFromMC(UUID playerId, String playerName, String subject) {
        if (!running) {
            sendPlayer(playerId, "The ticket system is disabled.");
            return;
        }
        String discordId = runtime.links().discord(playerId);
        if (discordId == null || discordId.isBlank()) {
            sendPlayer(playerId, runtime.messages().get("link-required"));
            return;
        }
        String catId = defaultCategoryId();
        runtime.runAsync(() -> {
            TicketCategory cat = getCategory(catId);
            String effectiveSubject = subject != null && !subject.isBlank()
                    ? subject : (cat != null ? cat.label() : "Support");
            TextChannel channel = createTicketChannel(playerName, effectiveSubject, catId,
                    discordId, playerId.toString());
            if (channel != null) {
                sendPlayer(playerId, runtime.messages().get("ticket-created", "%channel%", channel.getName()));
            } else {
                int max = Math.max(1, runtime.config().getInt("tickets.max-per-user", 3));
                String msg = counts.atLimit(ownerKeys(playerId.toString(), discordId), max)
                        ? runtime.messages().get("ticket-max-reached", "%max%", String.valueOf(max))
                        : runtime.messages().get("ticket-create-failed");
                sendPlayer(playerId, msg);
            }
        });
    }

    public void createTicketFromSlash(User user, String subject, SlashCommandInteractionEvent event) {
        if (!running) {
            event.reply("The ticket system is disabled.").setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> runtime.runAsync(() ->
                hook.sendMessage(createTicketMessage(user, subject, defaultCategoryId())).queue()));
    }

    public boolean handleButton(ButtonInteractionEvent event) {
        String id = event.getComponentId();
        if (!id.startsWith(PANEL_BUTTON_ID + ":")) return false;
        if (!isConfiguredGuild(event.getGuild())) {
            event.reply("Use ticket controls in the configured Discord server.").setEphemeral(true).queue();
            return true;
        }
        if (!running) {
            event.reply("The ticket system is disabled.").setEphemeral(true).queue();
            return true;
        }
        switch (id.substring(PANEL_BUTTON_ID.length() + 1)) {
            case "quick" -> {
                String def = defaultCategoryId();
                if (def == null) {
                    event.reply("No default ticket category is configured.").setEphemeral(true).queue();
                    return true;
                }
                event.deferReply(true).queue(hook -> runtime.runAsync(() ->
                        hook.editOriginal(createTicketForCategory(event.getUser(), def)).queue()));
            }
            case "close" -> handleClose(event);
            case "claim" -> handleClaim(event);
            case "transcript" -> handleTranscript(event);
            default -> event.reply("This ticket control is no longer available.").setEphemeral(true).queue();
        }
        return true;
    }

    public boolean handleSelect(StringSelectInteractionEvent event) {
        if (!PANEL_SELECT_ID.equals(event.getComponentId())) return false;
        if (!isConfiguredGuild(event.getGuild()) || event.getValues().isEmpty()) {
            event.reply("Use ticket controls in the configured Discord server.").setEphemeral(true).queue();
            return true;
        }
        if (!running) {
            event.reply("The ticket system is disabled.").setEphemeral(true).queue();
            return true;
        }
        String categoryId = event.getValues().get(0);
        event.deferReply(true).queue(hook -> runtime.runAsync(() ->
                hook.editOriginal(createTicketForCategory(event.getUser(), categoryId)).queue()));
        return true;
    }

    private void handleClose(ButtonInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        TextChannel channel = event.getChannel().asTextChannel();
        if (!counts.isOpen(channel.getId())) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-not-ticket-channel")))
                    .setEphemeral(true).queue();
            return;
        }
        if (!isSupport(member)) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-only-staff")))
                    .setEphemeral(true).queue();
            return;
        }
        if (!counts.beginClose(channel.getId())) {
            event.reply("This ticket is already closing or is no longer tracked.").setEphemeral(true).queue();
            return;
        }
        String staffName = member.getEffectiveName();
        event.reply(ModMessages.stripLegacy(runtime.messages().get("ticket-closed-message", "%staff%", staffName)))
                .queue(ignored -> runtime.scheduleOnce(
                        () -> deleteClosingTicket(channel, "Ticket closed by " + staffName), 5L, TimeUnit.SECONDS),
                        error -> counts.closeFailed(channel.getId()));
    }

    private void handleClaim(ButtonInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        TextChannel channel = event.getChannel().asTextChannel();
        if (!counts.isOpen(channel.getId())) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-not-ticket-channel")))
                    .setEphemeral(true).queue();
            return;
        }
        if (!isSupport(member)) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-only-staff")))
                    .setEphemeral(true).queue();
            return;
        }
        String staffId = event.getUser().getId();
        String name = member.getEffectiveName();
        event.deferReply(true).queue(hook -> runtime.runAsync(() -> {
            ClaimResult claim = claimTicket(channel.getId(), staffId);
            if (claim.staffId() == null) {
                hook.editOriginal("This ticket is closing or is no longer tracked.").queue();
            } else if (!claim.newlyClaimed()) {
                hook.editOriginal("This ticket is already assigned to <@" + claim.staffId() + ">.")
                        .setAllowedMentions(Collections.emptyList()).queue();
            } else {
                channel.sendMessage(ModMessages.stripLegacy(runtime.messages().get("ticket-claimed", "%staff%", name)))
                        .setAllowedMentions(Collections.emptyList())
                        .queue(ignored -> hook.editOriginal("Ticket assigned to you.").queue(),
                                err -> hook.editOriginal("Ticket assigned to you, but announcement failed.").queue());
            }
        }));
    }

    private void handleTranscript(ButtonInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        TextChannel channel = event.getChannel().asTextChannel();
        if (!counts.isOpen(channel.getId())) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-not-ticket-channel")))
                    .setEphemeral(true).queue();
            return;
        }
        if (!isSupport(member)) {
            event.reply(ModMessages.stripLegacy(runtime.messages().getRaw("ticket-only-staff")))
                    .setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> TicketTranscriptService.export(channel, runtime::runAsync)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        hook.editOriginal("Could not finish the transcript. Check history and attachment permissions.").queue();
                    } else if (result.messages() == 0) {
                        hook.editOriginal("Nothing to transcribe \u2014 this channel has no messages yet.").queue();
                    } else {
                        hook.editOriginal("Transcript generated: " + result.messages() + " messages in "
                                + result.urls().size() + " file(s), posted in " + channel.getAsMention() + ".").queue();
                    }
                }));
    }

    private synchronized ClaimResult claimTicket(String channelId, String staffId) {
        if (!running || !counts.isOpen(channelId)) return new ClaimResult(null, false);
        String previous = state.claimant(channelId);
        return new ClaimResult(state.claim(channelId, staffId), previous == null);
    }

    private void deleteClosingTicket(TextChannel channel, String reason) {
        String id = channel.getId();
        if (!running) {
            counts.closeFailed(id);
            return;
        }
        channel.delete().reason(reason).queue(success -> {
            counts.closed(id);
            state.remove(id);
        }, error -> counts.closeFailed(id));
    }

    public String createTicketForCategory(User user, String categoryId) {
        if (getCategory(categoryId) == null) return "That ticket category is no longer available.";
        return createTicketMessage(user, null, categoryId);
    }

    private String createTicketMessage(User user, String subject, String categoryId) {
        TicketCategory cat = getCategory(categoryId);
        String finalCatId = cat != null ? cat.id() : defaultCategoryId();
        if (finalCatId == null) return "No default ticket category is configured.";
        TicketCategory finalCat = getCategory(finalCatId);
        String effectiveSubject = subject != null && !subject.isBlank()
                ? subject : (finalCat != null ? finalCat.label() : "Support");
        TextChannel channel = createTicketChannel(user.getName(), effectiveSubject, finalCatId,
                user.getId(), user.getId());
        if (channel == null) {
            int max = Math.max(1, runtime.config().getInt("tickets.max-per-user", 3));
            if (counts.atLimit(ownerKeys(user.getId(), user.getId()), max)) {
                return "You have reached the maximum number of open tickets (" + max + ").";
            }
            return "Failed to create ticket. Please contact an admin.";
        }
        return "Ticket created. See " + channel.getAsMention();
    }

    private TextChannel createTicketChannel(String username, String subject, String categoryId,
                                            String discordId, String ownerKey) {
        Guild guild = runtime.bot().guild();
        if (guild == null || !running) return null;
        Category category = null;
        String categoryChannelId = runtime.config().getString("channels.ticket-category", "").trim();
        if (ModColorUtil.isUsableSnowflake(categoryChannelId)) {
            category = guild.getCategoryById(categoryChannelId);
        }
        Set<String> owners = ownerKeys(ownerKey, discordId);
        int max = Math.max(1, runtime.config().getInt("tickets.max-per-user", 3));
        if (!counts.reserve(owners, max)) return null;
        int ticketNumber;
        synchronized (counter) {
            ticketNumber = counter.incrementAndGet();
            runtime.storage().setData("ticket-counter", ticketNumber);
        }
        TicketCategory cat = getCategory(categoryId);
        String channelName = "ticket-" + String.format(Locale.ROOT, "%04d", ticketNumber)
                + "-" + username.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "");
        try {
            var builder = guild.createTextChannel(channelName)
                    .setTopic(OWNER_TOPIC_PREFIX + String.join(",", new TreeSet<>(owners)));
            if (category != null) builder = builder.setParent(category);
            builder = builder.addPermissionOverride(guild.getPublicRole(),
                    EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL));
            for (String roleId : runtime.config().getStringList("tickets.support-roles")) {
                if (!ModColorUtil.isUsableSnowflake(roleId)) continue;
                var role = guild.getRoleById(roleId.trim());
                if (role != null) {
                    builder = builder.addPermissionOverride(role,
                            EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND),
                            EnumSet.noneOf(Permission.class));
                }
            }
            if (discordId != null) {
                Member member = guild.retrieveMemberById(discordId).complete();
                if (member != null) {
                    builder = builder.addMemberPermissionOverride(member.getIdLong(),
                            EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND),
                            EnumSet.noneOf(Permission.class));
                }
            }
            builder = builder.addMemberPermissionOverride(guild.getSelfMember().getIdLong(),
                    EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY),
                    EnumSet.noneOf(Permission.class));
            TextChannel channel = builder.complete();
            counts.opened(channel.getId(), owners);
            state.restore(channel.getId(), TicketState.createdAt(channel.getId()), null);
            sendWelcome(channel, username, subject, cat, ticketNumber);
            return channel;
        } catch (RuntimeException failure) {
            counts.release(owners);
            runtime.logger().warning("Failed to create ticket channel: " + failure.getMessage());
            return null;
        }
    }

    private void sendWelcome(TextChannel channel, String username, String subject,
                             TicketCategory cat, int number) {
        String color = cat != null ? cat.colorHex()
                : runtime.config().getString("tickets.panel.color", "#5865F2");
        String label = cat != null ? cat.label() : "Support";
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor("Support Ticket", null, channel.getGuild().getIconUrl())
                .setTitle(label)
                .setDescription("Hello **" + username + "**, a staff member will be with you shortly.\n"
                        + "Please describe your issue in detail and avoid pinging staff.")
                .addField("Subject", subject != null ? subject : label, false)
                .addField("Category", label, true)
                .addField("Opened by", "`" + username + "`", true)
                .setColor(ModColorUtil.parseHexInt(color, 0x5865F2))
                .setFooter("Ticket #" + number + " \u2022 Use the buttons below to manage")
                .setTimestamp(Instant.now());
        channel.sendMessageEmbeds(embed.build())
                .setComponents(ActionRow.of(
                        Button.danger(PANEL_BUTTON_ID + ":close", "\u274c Close Ticket"),
                        Button.success(PANEL_BUTTON_ID + ":claim", "\u2705 Claim Ticket"),
                        Button.secondary(PANEL_BUTTON_ID + ":transcript", "\ud83d\udcdd Transcript")))
                .queue(ignored -> { }, err -> { });
    }

    public boolean postPanel(TextChannel channel) {
        if (channel == null) return false;
        Map<String, TicketCategory> cats = getCategories();
        if (cats.isEmpty()) {
            runtime.logger().warning("No ticket categories configured; skipping panel post.");
            return false;
        }
        ModConfig config = runtime.config();
        Guild guild = channel.getGuild();
        String iconUrl = guild.getIconUrl() != null ? guild.getIconUrl() + "?size=256" : null;
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(guild.getName(), null, iconUrl)
                .setTitle(config.getString("tickets.panel.title", "Support Center"))
                .setDescription(config.getString("tickets.panel.description",
                        "Need help? Pick a category below to open a private ticket."))
                .setColor(ModColorUtil.parseHexInt(config.getString("tickets.panel.color", "#5865F2"), 0x5865F2))
                .addField("Members", String.valueOf(guild.getMemberCount()), true)
                .addField("Channels", String.valueOf(guild.getTextChannels().size()), true)
                .addField("Privacy", "Tickets are private to you and staff.", true)
                .setFooter(config.getString("tickets.panel.footer", "ZDiscord Ticket System"))
                .setTimestamp(Instant.now());
        String thumbnail = config.getString("tickets.panel.thumbnail", "");
        if (!thumbnail.isBlank()) embed.setThumbnail(thumbnail);
        else if (iconUrl != null) embed.setThumbnail(iconUrl);
        String image = config.getString("tickets.panel.image", "");
        if (!image.isBlank()) embed.setImage(image);

        StringBuilder list = new StringBuilder();
        StringSelectMenu.Builder menu = StringSelectMenu.create(PANEL_SELECT_ID)
                .setPlaceholder("Select a ticket category")
                .setMinValues(1)
                .setMaxValues(1);
        for (TicketCategory cat : cats.values()) {
            list.append(cat.emoji()).append(" **").append(cat.label()).append("** \u2014 ")
                    .append(cat.description()).append("\n");
            String desc = cat.description().length() > 100
                    ? cat.description().substring(0, 97) + "..." : cat.description();
            menu.addOption(cat.displayLabel(), cat.id(), desc);
        }
        embed.addField("Categories", list.toString(), false);
        channel.sendMessageEmbeds(embed.build()).setComponents(List.of(
                ActionRow.of(menu.build()),
                ActionRow.of(Button.primary(PANEL_BUTTON_ID + ":quick", "\u26a1 Quick Open"))))
                .queue(ignored -> { }, err -> { });
        return true;
    }

    public Map<String, TicketCategory> getCategories() {
        Map<String, TicketCategory> out = new LinkedHashMap<>();
        Object raw = runtime.config().raw("tickets.categories");
        if (raw instanceof Map<?, ?> sec) {
            for (Map.Entry<?, ?> entry : sec.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> c)) continue;
                String id = String.valueOf(entry.getKey());
                out.put(id, new TicketCategory(id,
                        str(c, "label", id), str(c, "description", ""),
                        str(c, "emoji", ""), str(c, "color", "#5865F2")));
            }
            return out;
        }
        for (Map<String, Object> entry : runtime.config().getMapList("tickets.categories")) {
            Object idObj = entry.get("id");
            if (idObj == null) continue;
            String id = idObj.toString();
            out.put(id, new TicketCategory(id,
                    str(entry, "label", id), str(entry, "description", ""),
                    str(entry, "emoji", ""), str(entry, "color", "#5865F2")));
        }
        return out;
    }

    public TicketCategory getCategory(String id) {
        if (id == null) return null;
        Map<String, TicketCategory> cats = getCategories();
        TicketCategory direct = cats.get(id);
        if (direct != null) return direct;
        for (TicketCategory cat : cats.values()) {
            if (id.equals(cat.label()) || id.equals(cat.displayLabel())) return cat;
        }
        return null;
    }

    public String defaultCategoryId() {
        Map<String, TicketCategory> cats = getCategories();
        return cats.isEmpty() ? null : cats.keySet().iterator().next();
    }

    private Set<String> ownerKeys(String owner, String discord) {
        Set<String> keys = new HashSet<>();
        if (owner != null && !owner.isBlank()) keys.add(owner);
        if (discord != null && !discord.isBlank()) keys.add(discord);
        if (owner != null) {
            try {
                String linked = runtime.links().discord(UUID.fromString(owner));
                if (linked != null) keys.add(linked);
            } catch (IllegalArgumentException notUuid) {
                UUID linked = runtime.links().player(owner);
                if (linked != null) keys.add(linked.toString());
            }
        }
        return keys;
    }

    private boolean isConfiguredGuild(Guild guild) {
        return guild != null && guild.getId().equals(runtime.config().getString("bot.guild-id", "").trim());
    }

    private boolean isSupport(Member member) {
        if (member.hasPermission(Permission.ADMINISTRATOR)) return true;
        for (String roleId : runtime.config().getStringList("tickets.support-roles")) {
            if (member.getRoles().stream().anyMatch(r -> r.getId().equals(roleId.trim()))) return true;
        }
        return false;
    }

    private void sendPlayer(UUID playerId, String message) {
        ModServerAdapter adapter = runtime.adapter();
        if (adapter != null) adapter.sendToPlayer(playerId, message);
    }

    private static String str(Map<?, ?> map, String key, String fallback) {
        Object value = map.get(key);
        return value == null ? fallback : value.toString();
    }
}
