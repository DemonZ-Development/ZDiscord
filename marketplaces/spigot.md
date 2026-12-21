[CENTER][URL=https://demonz.org][IMG]https://raw.githubusercontent.com/DemonZ-Development/ZDiscord/main/assets/banner-card.webp[/IMG][/URL]
[SIZE=6][B]ZDiscord[/B][/SIZE]
Discord integration for Minecraft 26.x servers.[/CENTER]

ZDiscord connects your Minecraft server to Discord with native JDA 6 slash commands, buttons, and dropdown menus. Chat flows both ways with no required plugin dependencies, alongside tickets, linking, status panels, leaderboards, and seasonal events.

It is:
[LIST]
[*][B]fast and async[/B] - message delivery runs on a bounded async relay queue with rate-limited webhook retries and Folia-safe scheduling.
[*][B]modular[/B] - 20 toggleable modules live in one config file, and [ICODE]/setup[/ICODE] configures channels from Discord.
[*][B]built for 26.x[/B] - runs on Paper 26.1+, Folia, Spigot 26.1+, and Purpur for Java Edition 26.1 through 26.4.1 (Java 25+), with hybrid server detection (Youer, Cardboard, Mohist, Arclight, Magma) and native server-side Fabric, NeoForge, and Forge builds.
[*][B]flexible storage[/B] - YAML works out of the box; optional MySQL 8.0+ bundles Connector/J in the plugin JAR.
[*][B]skin-aware[/B] - webhooks and profile cards pull restored skins from SkinsRestorer when installed, with Java and Bedrock fallbacks.
[*][B]free and open source[/B] - released under the Apache License 2.0 with full source code on GitHub.
[/LIST]

[SIZE=4][B]Also Included[/B][/SIZE]
[LIST]
[*][B]Two-way chat and staff tools[/B] - webhook chat bridge with reply quotes and clickable attachments, [ICODE]/sc[/ICODE] staff chat, console streaming with an allowlisted [ICODE]![/ICODE] prefix, anti-raid lockdown, and command logging.
[*][B]Tickets and linking[/B] - private support channels with category dropdowns, persistent staff claims, 48-hour inactivity auto-close ([ICODE]0[/ICODE] disables), and split Markdown transcripts; one-time link codes with optional [ICODE]linking.required: false[/ICODE] enforcement.
[*][B]Stats, profiles, and socials[/B] - auto-updating server status and live stats embeds, paginated leaderboards, [ICODE]/profile [player][/ICODE] cards with NameMC links, player follow join DMs, voice-channel tab indicators, and anonymous [ICODE]/confess[/ICODE] (off until [ICODE]channels.confessions[/ICODE] is set).
[*][B]Events and role sync[/B] - Halloween ([ICODE]10-31[/ICODE]) and Winter ([ICODE]12-15[/ICODE] to [ICODE]01-05[/ICODE]) mob hunts with opt-in cosmetics ([ICODE]cosmetics.enabled: false[/ICODE]), yearly festival countdowns sending wishes to console and admins only, and bidirectional Discord to LuckPerms role sync ([ICODE]mappings: [][/ICODE] by default).
[*][B]Optional integrations[/B] - built-in hooks for LuckPerms, SkinsRestorer, Floodgate, Geyser-Spigot, Onlysleep, and RedstoneReboot. [ICODE]craftyai.enabled[/ICODE] ships [ICODE]false[/ICODE] and requires an API key and endpoint.
[/LIST]

[SPOILER="Permissions"]
[LIST]
[*][ICODE]zdiscord.admin[/ICODE] (op) - reload, status, diagnostics, panel, lockdown, update, dump
[*][ICODE]zdiscord.discord[/ICODE] (true) - view the Discord invite link
[*][ICODE]zdiscord.link[/ICODE] (true) - generate a link code
[*][ICODE]zdiscord.chat[/ICODE] (true) - forward player chat to Discord
[*][ICODE]zdiscord.ticket[/ICODE] (true) - open a support ticket
[*][ICODE]zdiscord.halloween[/ICODE] (true) - view Halloween event status and standings
[*][ICODE]zdiscord.winter[/ICODE] (true) - view Winter event status and standings
[*][ICODE]zdiscord.festivals[/ICODE] (true) - view festival countdowns and dates
[*][ICODE]zdiscord.roles[/ICODE] (op) - manage Discord to LuckPerms role sync
[*][ICODE]zdiscord.embed[/ICODE] (op) - send a custom embed
[*][ICODE]zdiscord.staffchat[/ICODE] (op) - use staff chat
[*][ICODE]zdiscord.confess[/ICODE] (true) - post anonymous confessions
[*][ICODE]zdiscord.bypass.antiraid[/ICODE] (op) - bypass anti-raid checks
[*][ICODE]zdiscord.bypass.link[/ICODE] (op) - bypass link-to-join enforcement
[/LIST]
[/SPOILER]

For full command tables and configuration details, see the [URL=https://github.com/DemonZ-Development/ZDiscord/wiki]GitHub Wiki[/URL].

[SIZE=4][B]Quick Start[/B][/SIZE]
[LIST=1]
[*]Drop [ICODE]ZDiscord-1.6.0.jar[/ICODE] into your server's [ICODE]plugins/[/ICODE] folder (requires Java 25 and Minecraft 26.1 through 26.4.1).
[*]Start the server once to generate [ICODE]plugins/ZDiscord/config.yml[/ICODE] and [ICODE]messages.yml[/ICODE].
[*]Set [ICODE]bot.token[/ICODE] and [ICODE]bot.guild-id[/ICODE] (with Server Members and Message Content intents enabled), then restart.
[*]Run [ICODE]/setup[/ICODE] in Discord to pick channels and roles, or edit [ICODE]config.yml[/ICODE] and run [ICODE]/zdiscord reload[/ICODE].
[/LIST]

[SIZE=4][B]Useful Links[/B][/SIZE]
For the latest jars and quick updates, head to [URL=https://demonz.org]demonz.org[/URL].

Setup guides, commands, permissions, and developer API docs live on the [URL=https://github.com/DemonZ-Development/ZDiscord/wiki]wiki[/URL].

If you hit a bug or have a feature request, [URL=https://github.com/DemonZ-Development/ZDiscord/issues]open an issue on GitHub[/URL].
