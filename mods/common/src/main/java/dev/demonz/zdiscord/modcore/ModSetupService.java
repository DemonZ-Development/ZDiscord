package dev.demonz.zdiscord.modcore;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.GenericInteractionCreateEvent;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.modals.Modal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ModSetupService {

    private record ModuleInfo(String name, String configPath, String description) {
    }

    private static final String MODULE_MENU_ID = "zdiscord_setup_module";
    private static final String SUPPORT_ROLE_MENU_ID = "zdiscord_setup_support_role";
    private static final String CHANNEL_MENU_PREFIX = "zdiscord_setup_channel:";
    private static final String TICKET_CATEGORY_MENU_ID = "zdiscord_setup_ticket_cat_menu";
    private static final String TICKET_CATEGORY_MODAL_PREFIX = "zdiscord_setup_ticket_modal:";
    private static final String BTN_ADD = "zdiscord_setup_ticket_add";
    private static final String BTN_EDIT = "zdiscord_setup_ticket_edit";
    private static final String BTN_REMOVE = "zdiscord_setup_ticket_remove";
    private static final String BTN_UP = "zdiscord_setup_ticket_up";
    private static final String BTN_DOWN = "zdiscord_setup_ticket_down";
    private static final String BTN_DONE = "zdiscord_setup_ticket_done";
    private static final String BTN_CANCEL = "zdiscord_setup_ticket_cancel";
    private static final String BTN_CONFIRM_REMOVE = "zdiscord_setup_ticket_confirm_remove:";

    private static final Map<String, ModuleInfo> MODULES = new LinkedHashMap<>();

    static {
        MODULES.put("chat", new ModuleInfo("Chat Bridge", "channels.chat",
                "Syncs Minecraft and Discord chat in real time."));
        MODULES.put("status", new ModuleInfo("Live Status", "channels.status",
                "Auto-updating server status panel."));
        MODULES.put("events", new ModuleInfo("Events", "channels.events",
                "Join, quit, death, and advancement events."));
        MODULES.put("console", new ModuleInfo("Console", "channels.console",
                "Server console output streamed to Discord."));
        MODULES.put("tickets", new ModuleInfo("Tickets", "tickets.panel-channel",
                "Support ticket system with private channels."));
        MODULES.put("staffchat", new ModuleInfo("Staff Chat", "staff-chat.channel",
                "Private staff communication bridge."));
        MODULES.put("cmdlog", new ModuleInfo("Command Logger", "command-logger.channel",
                "Logs dangerous command executions."));
        MODULES.put("performance", new ModuleInfo("Performance", "channels.performance",
                "TPS and memory alerts when thresholds are exceeded."));
        MODULES.put("achievements", new ModuleInfo("Achievements", "channels.achievements",
                "Player advancement announcements."));
        MODULES.put("confessions", new ModuleInfo("Confessions", "channels.confessions",
                "Anonymous confessions via /confess."));
    }

    private final ModRuntime runtime;
    private final Map<String, String> selectedCategories = new java.util.concurrent.ConcurrentHashMap<>();

    public ModSetupService(ModRuntime runtime) {
        this.runtime = runtime;
    }

    public void handleSlash(SlashCommandInteractionEvent event) {
        if (!isAdmin(event.getMember())) {
            event.reply("You need **Administrator** permission to use this command.")
                    .setEphemeral(true).queue();
            return;
        }
        Guild guild = event.getGuild();
        String guildIcon = guild != null && guild.getIconUrl() != null
                ? guild.getIconUrl() + "?size=128"
                : event.getJDA().getSelfUser().getEffectiveAvatarUrl();
        int online = runtime.adapter() == null ? 0 : runtime.adapter().onlineCount();
        int max = runtime.adapter() == null ? 0 : runtime.adapter().maxPlayers();
        int configured = 0;
        StringBuilder statusLines = new StringBuilder();
        StringSelectMenu.Builder menu = StringSelectMenu.create(MODULE_MENU_ID)
                .setPlaceholder("Select a module to configure")
                .setMinValues(1)
                .setMaxValues(1);
        for (Map.Entry<String, ModuleInfo> entry : MODULES.entrySet()) {
            ModuleInfo info = entry.getValue();
            String val = runtime.config().getString(info.configPath(), "").trim();
            boolean set = isSet(val);
            if (set) {
                configured++;
                statusLines.append("**").append(entry.getKey()).append("** -> <#").append(val).append(">\n");
            } else {
                statusLines.append(entry.getKey()).append(" (not configured)\n");
            }
            String desc = (set ? "Configured" : "Not set") + "  \u2022  " + info.description();
            menu.addOption(entry.getKey(), entry.getKey(), ModColorUtil.limit(desc, 100));
        }
        int catCount = categories().size();
        String catLine = catCount == 0 ? "Ticket categories: none yet"
                : catCount + " ticket categor" + (catCount == 1 ? "y" : "ies") + " configured";
        EmbedBuilder panel = new EmbedBuilder()
                .setAuthor("ZDiscord Setup Wizard", null, guildIcon)
                .setTitle("Configure your server integration")
                .setDescription("Pick a module from the dropdown below to configure it.\n"
                        + "Each module has a guided flow with sensible defaults.")
                .setColor(ModColorUtil.parseHex("#5865F2"))
                .setThumbnail(guildIcon)
                .addField("Connection",
                        (runtime.bot().isConnected() ? "Bot online" : "Bot not connected")
                                + "\n" + online + "/" + max + " players", true)
                .addField("Progress", configured + "/" + MODULES.size() + " modules\n" + catLine, true)
                .addField("Module status", statusLines.toString(), false)
                .setFooter("ZDiscord v" + runtime.version() + "  \u2022  /setup for this wizard")
                .setTimestamp(Instant.now());
        event.replyEmbeds(panel.build())
                .addComponents(ActionRow.of(menu.build()))
                .queue();
    }

    public boolean handleStringSelect(StringSelectInteractionEvent event) {
        String id = event.getComponentId();
        if (!MODULE_MENU_ID.equals(id) && !TICKET_CATEGORY_MENU_ID.equals(id)) return false;
        if (!isAdmin(event.getMember()) || event.getValues().isEmpty()) {
            event.reply("Only administrators can configure modules.").setEphemeral(true).queue();
            return true;
        }
        if (MODULE_MENU_ID.equals(id)) {
            String module = event.getValues().get(0);
            ModuleInfo info = MODULES.get(module);
            if (info == null) {
                event.reply("Unknown module.").setEphemeral(true).queue();
                return true;
            }
            String title = "tickets".equals(module) ? "Ticket Setup  \u2014  Step 1 of 3"
                    : "Configure " + info.name();
            EmbedBuilder prompt = new EmbedBuilder()
                    .setTitle(title)
                    .setDescription(info.description() + "\n\nSelect a text channel to link this module to.")
                    .setColor(ModColorUtil.parseHex("#5865F2"))
                    .setTimestamp(Instant.now());
            EntitySelectMenu channelMenu = EntitySelectMenu.create(
                    CHANNEL_MENU_PREFIX + module, EntitySelectMenu.SelectTarget.CHANNEL)
                    .setPlaceholder("Select a channel")
                    .setMinValues(1)
                    .setMaxValues(1)
                    .build();
            event.replyEmbeds(prompt.build()).addComponents(ActionRow.of(channelMenu))
                    .setEphemeral(true).queue();
        } else {
            selectedCategories.put(event.getUser().getId(), event.getValues().get(0));
            showCategoryManager(event);
        }
        return true;
    }

    public boolean handleEntitySelect(EntitySelectInteractionEvent event) {
        String id = event.getComponentId();
        if (!id.startsWith(CHANNEL_MENU_PREFIX) && !SUPPORT_ROLE_MENU_ID.equals(id)) return false;
        if (!isAdmin(event.getMember())) {
            event.reply("Only administrators can configure modules.").setEphemeral(true).queue();
            return true;
        }
        if (id.startsWith(CHANNEL_MENU_PREFIX)) {
            String module = id.substring(CHANNEL_MENU_PREFIX.length());
            ModuleInfo info = MODULES.get(module);
            if (info == null || event.getMentions().getChannels().isEmpty()
                    || !(event.getMentions().getChannels().get(0) instanceof TextChannel channel)) {
                event.reply("Please select a text channel.").setEphemeral(true).queue();
                return true;
            }
            if ("tickets".equals(module)) {
                save("tickets.panel-channel", channel.getId());
                save("channels.ticket-category",
                        channel.getParentCategory() != null ? channel.getParentCategory().getId() : "");
                EntitySelectMenu roleMenu = EntitySelectMenu.create(
                        SUPPORT_ROLE_MENU_ID, EntitySelectMenu.SelectTarget.ROLE)
                        .setPlaceholder("Select the support role")
                        .setMinValues(1)
                        .setMaxValues(1)
                        .build();
                event.replyEmbeds(new EmbedBuilder()
                        .setTitle("Ticket Setup  \u2014  Step 2 of 3")
                        .setDescription("Pick the support role that should have access to every ticket.")
                        .setColor(ModColorUtil.parseHex("#5865F2"))
                        .build()).addComponents(ActionRow.of(roleMenu)).setEphemeral(true).queue();
            } else {
                save(info.configPath(), channel.getId());
                runtime.reloadModulesOnly();
                event.replyEmbeds(new EmbedBuilder()
                        .setDescription(info.name() + " has been linked to " + channel.getAsMention() + ".")
                        .setColor(ModColorUtil.parseHex("#2ECC71"))
                        .build()).setEphemeral(true).queue();
            }
        } else {
            if (event.getMentions().getRoles().isEmpty()) {
                event.reply("Please select a support role.").setEphemeral(true).queue();
                return true;
            }
            Role role = event.getMentions().getRoles().get(0);
            save("tickets.support-roles", Collections.singletonList(role.getId()));
            showCategoryManager(event);
        }
        return true;
    }

    public boolean handleButton(ButtonInteractionEvent event) {
        String id = event.getComponentId();
        if (!id.startsWith("zdiscord_setup_ticket_")) return false;
        if (!isAdmin(event.getMember())) {
            event.reply("Only administrators can configure modules.").setEphemeral(true).queue();
            return true;
        }
        String userId = event.getUser().getId();
        if (BTN_ADD.equals(id)) {
            event.replyModal(categoryModal("new", null)).queue();
        } else if (BTN_EDIT.equals(id)) {
            String picked = selectedCategories.get(userId);
            Map<String, Object> existing = findCategory(picked);
            if (existing == null) {
                event.reply("Pick a category from the dropdown first.").setEphemeral(true).queue();
            } else {
                event.replyModal(categoryModal(picked, existing)).queue();
            }
        } else if (BTN_REMOVE.equals(id)) {
            String picked = selectedCategories.get(userId);
            if (findCategory(picked) == null) {
                event.reply("Pick a category from the dropdown first.").setEphemeral(true).queue();
            } else {
                event.reply("Remove category `" + picked + "`?")
                        .addComponents(ActionRow.of(
                                Button.danger(BTN_CONFIRM_REMOVE + picked, "Confirm Remove"),
                                Button.secondary(BTN_CANCEL, "Cancel")))
                        .setEphemeral(true).queue();
            }
        } else if (id.startsWith(BTN_CONFIRM_REMOVE)) {
            String target = id.substring(BTN_CONFIRM_REMOVE.length());
            List<Map<String, Object>> cats = new ArrayList<>(categories());
            cats.removeIf(c -> target.equals(String.valueOf(c.get("id"))));
            save("tickets.categories", cats);
            selectedCategories.remove(userId);
            showCategoryManager(event);
        } else if (BTN_UP.equals(id) || BTN_DOWN.equals(id)) {
            moveCategory(selectedCategories.get(userId), BTN_UP.equals(id) ? -1 : 1);
            showCategoryManager(event);
        } else if (BTN_DONE.equals(id)) {
            String channelId = runtime.config().getString("tickets.panel-channel", "").trim();
            TextChannel channel = runtime.bot().channelById(channelId);
            if (channel != null && runtime.tickets().postPanel(channel)) {
                event.reply("Ticket panel posted in " + channel.getAsMention() + ".").setEphemeral(true).queue();
            } else {
                event.reply("Configure a ticket channel and at least one category first.").setEphemeral(true).queue();
            }
        } else if (BTN_CANCEL.equals(id)) {
            event.reply("Cancelled.").setEphemeral(true).queue();
        }
        return true;
    }

    public boolean handleModal(ModalInteractionEvent event) {
        String id = event.getModalId();
        if (!id.startsWith(TICKET_CATEGORY_MODAL_PREFIX)) return false;
        if (!isAdmin(event.getMember())) {
            event.reply("Only administrators can configure modules.").setEphemeral(true).queue();
            return true;
        }
        String key = id.substring(TICKET_CATEGORY_MODAL_PREFIX.length());
        String catId = modalVal(event, "id").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        String label = modalVal(event, "label");
        String desc = modalVal(event, "description");
        String emoji = modalVal(event, "emoji");
        String color = modalVal(event, "color");
        if (catId.isEmpty() || label.isEmpty()) {
            event.reply("Category ID and label are required.").setEphemeral(true).queue();
            return true;
        }
        if (!color.matches("^#?[0-9a-fA-F]{6}$")) color = "#5865F2";
        if (!color.startsWith("#")) color = "#" + color;

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", catId);
        entry.put("label", label);
        entry.put("description", desc);
        entry.put("emoji", emoji);
        entry.put("color", color.toUpperCase(Locale.ROOT));

        List<Map<String, Object>> cats = new ArrayList<>(categories());
        if ("new".equals(key)) {
            cats.removeIf(c -> catId.equals(String.valueOf(c.get("id"))));
            cats.add(entry);
        } else {
            boolean replaced = false;
            for (int i = 0; i < cats.size(); i++) {
                if (key.equals(String.valueOf(cats.get(i).get("id")))) {
                    cats.set(i, entry);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) cats.add(entry);
        }
        save("tickets.categories", cats);
        selectedCategories.put(event.getUser().getId(), catId);
        showCategoryManager(event);
        return true;
    }

    private void showCategoryManager(GenericInteractionCreateEvent event) {
        List<Map<String, Object>> cats = categories();
        StringBuilder desc = new StringBuilder();
        if (cats.isEmpty()) {
            desc.append("No categories configured yet.");
        } else {
            for (Map<String, Object> c : cats) {
                desc.append(c.getOrDefault("emoji", "")).append(" **")
                        .append(c.getOrDefault("label", c.get("id"))).append("** (`")
                        .append(c.get("id")).append("`)\n");
            }
        }
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("Ticket Categories  \u2014  Step 3 of 3")
                .setDescription(desc + "\n\nUse the buttons below to manage categories.")
                .setColor(ModColorUtil.parseHex("#5865F2"))
                .setTimestamp(Instant.now());
        List<ActionRow> rows = new ArrayList<>();
        rows.add(ActionRow.of(
                Button.success(BTN_ADD, "Add"),
                Button.primary(BTN_EDIT, "Edit"),
                Button.danger(BTN_REMOVE, "Remove"),
                Button.secondary(BTN_UP, "Move up"),
                Button.secondary(BTN_DOWN, "Move down")));
        if (!cats.isEmpty()) {
            StringSelectMenu.Builder select = StringSelectMenu.create(TICKET_CATEGORY_MENU_ID)
                    .setPlaceholder("Pick a category")
                    .setMinValues(1)
                    .setMaxValues(1);
            for (Map<String, Object> c : cats) {
                String cid = String.valueOf(c.get("id"));
                String label = String.valueOf(c.getOrDefault("label", cid));
                String cdesc = String.valueOf(c.getOrDefault("description", "(no description)"));
                select.addOption(ModColorUtil.limit(label, 100), cid, ModColorUtil.limit(cdesc, 100));
            }
            rows.add(ActionRow.of(select.build()));
        }
        rows.add(ActionRow.of(Button.success(BTN_DONE, "Done & post panel")));
        if (event instanceof ButtonInteractionEvent btn) {
            btn.replyEmbeds(embed.build()).addComponents(rows).setEphemeral(true).queue();
        } else if (event instanceof StringSelectInteractionEvent sel) {
            sel.editMessageEmbeds(embed.build()).setComponents(rows).queue();
        } else if (event instanceof EntitySelectInteractionEvent ent) {
            ent.replyEmbeds(embed.build()).addComponents(rows).setEphemeral(true).queue();
        } else if (event instanceof ModalInteractionEvent mod) {
            mod.replyEmbeds(embed.build()).addComponents(rows).setEphemeral(true).queue();
        }
    }

    private Modal categoryModal(String key, Map<String, Object> existing) {
        return Modal.create(TICKET_CATEGORY_MODAL_PREFIX + key,
                "new".equals(key) ? "Add Ticket Category" : "Edit Ticket Category")
                .addComponents(
                        Label.of("Category ID", TextInput.create("id", TextInputStyle.SHORT)
                                .setValue(existing == null ? "" : String.valueOf(existing.getOrDefault("id", "")))
                                .setRequired(true).build()),
                        Label.of("Label", TextInput.create("label", TextInputStyle.SHORT)
                                .setValue(existing == null ? "" : String.valueOf(existing.getOrDefault("label", "")))
                                .setRequired(true).build()),
                        Label.of("Description", TextInput.create("description", TextInputStyle.SHORT)
                                .setValue(existing == null ? "" : String.valueOf(existing.getOrDefault("description", "")))
                                .setRequired(false).build()),
                        Label.of("Emoji", TextInput.create("emoji", TextInputStyle.SHORT)
                                .setValue(existing == null ? "" : String.valueOf(existing.getOrDefault("emoji", "")))
                                .setRequired(false).build()),
                        Label.of("Hex Color", TextInput.create("color", TextInputStyle.SHORT)
                                .setValue(existing == null ? "#5865F2" : String.valueOf(existing.getOrDefault("color", "#5865F2")))
                                .setRequired(false).build()))
                .build();
    }

    private List<Map<String, Object>> categories() {
        return runtime.config().getMapList("tickets.categories");
    }

    private Map<String, Object> findCategory(String id) {
        if (id == null) return null;
        for (Map<String, Object> c : categories()) {
            if (id.equals(String.valueOf(c.get("id")))) return c;
        }
        return null;
    }

    private void moveCategory(String id, int delta) {
        if (id == null) return;
        List<Map<String, Object>> cats = new ArrayList<>(categories());
        for (int i = 0; i < cats.size(); i++) {
            if (id.equals(String.valueOf(cats.get(i).get("id")))) {
                int target = i + delta;
                if (target < 0 || target >= cats.size()) return;
                Collections.swap(cats, i, target);
                save("tickets.categories", cats);
                return;
            }
        }
    }

    private void save(String path, Object value) {
        runtime.config().set(path, value);
        runtime.config().save();
    }

    private boolean isAdmin(Member member) {
        return member != null
                && member.getGuild().getId().equals(runtime.config().getString("bot.guild-id", "").trim())
                && member.hasPermission(Permission.ADMINISTRATOR);
    }

    private static boolean isSet(String val) {
        return val != null && !val.isBlank() && !val.startsWith("YOUR_") && ModColorUtil.isUsableSnowflake(val);
    }

    private static String modalVal(ModalInteractionEvent event, String name) {
        var mapping = event.getValue(name);
        return mapping == null ? "" : mapping.getAsString().trim();
    }
}
