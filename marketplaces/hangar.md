[![ZDiscord](https://raw.githubusercontent.com/DemonZ-Development/ZDiscord/main/assets/banner-card.webp)](https://demonz.org)
# ZDiscord

ZDiscord connects your Minecraft server to Discord with native JDA 6 slash commands, buttons, and dropdown menus. Chat flows both ways with no required plugin dependencies, alongside tickets, linking, status panels, leaderboards, and seasonal events.

It is:

* **Folia-ready and async** - message delivery runs on a bounded async relay queue with rate-limited webhook retries and built-in regionized scheduling.
* **modular** - 20 toggleable modules share one config schema, and `/setup` configures channels from Discord.
* **built for 26.x** - runs on Paper 26.1+, Folia, Spigot 26.1+, and Purpur for Java Edition 26.1 through 26.4.1 (Java 25+), with hybrid server detection (Youer, Cardboard, Mohist, Arclight, Magma) and runtime loader probing.
* **flexible storage** - YAML works without a database; optional MySQL 8.0+ bundles the Connector/J driver inside the plugin JAR.
* **skin-aware** - chat webhooks and profile cards use SkinsRestorer when present, with Java and Bedrock fallbacks.
* **free and open source** - released under the Apache License 2.0 with full source code on GitHub.

### Also Included

* **Two-way chat and staff tools** - webhook chat bridge with reply quotes and clickable attachments, `/sc` staff chat, console streaming with an allowlisted `!` prefix, anti-raid lockdown, and command logging.
* **Tickets and linking** - private support channels with category dropdowns, persistent staff claims, 48-hour inactivity auto-close (`0` disables), and split Markdown transcripts; one-time link codes with optional `linking.required: false` enforcement.
* **Stats, profiles, and socials** - auto-updating server status and live stats embeds, paginated leaderboards, `/profile [player]` cards with NameMC links, player follow join DMs, voice-channel tab indicators, and anonymous `/confess` (off until `channels.confessions` is set).
* **Events and role sync** - Halloween (`10-31`) and Winter (`12-15` to `01-05`) mob hunts with opt-in cosmetics (`cosmetics.enabled: false`), yearly festival countdowns sending wishes to console and admins only, and bidirectional Discord to LuckPerms role sync (`mappings: []` by default).
* **Optional integrations** - built-in hooks for LuckPerms, SkinsRestorer, Floodgate, Geyser-Spigot, Onlysleep, and RedstoneReboot. `craftyai.enabled` ships `false` and requires an API key and endpoint.

For full command tables, permissions, and configuration details, see the [GitHub Wiki](https://github.com/DemonZ-Development/ZDiscord/wiki). Dedicated server-side builds for Fabric, NeoForge, and Forge also ship alongside the plugin.

### Quick Start
1. Drop `ZDiscord-1.6.0.jar` into your server's `plugins/` folder (requires Java 25 and Minecraft 26.1 through 26.4.1).
2. Start the server once to create `plugins/ZDiscord/config.yml` and `messages.yml`.
3. Set `bot.token` and `bot.guild-id` (with Server Members and Message Content intents enabled), then restart.
4. Run `/setup` in Discord to assign channels and roles, or edit `config.yml` and run `/zdiscord reload`.

### Useful Links
For the latest jars and quick updates, head to [demonz.org](https://demonz.org).

Setup guides, commands, permissions, and developer API docs live on the [wiki](https://github.com/DemonZ-Development/ZDiscord/wiki).

If you hit a bug or have a feature request, [open an issue on GitHub](https://github.com/DemonZ-Development/ZDiscord/issues).
