[![ZDiscord](https://raw.githubusercontent.com/DemonZ-Development/ZDiscord/main/assets/banner-card.webp)](https://demonz.org)
# ZDiscord

ZDiscord connects your Minecraft server to Discord with native JDA 6 slash commands, buttons, and dropdown menus. Chat flows both ways with no required dependencies, alongside tickets, linking, status panels, leaderboards, and seasonal events.

It is:

* **fast and async** - message delivery runs on a bounded async relay queue with rate-limited webhook retries and Folia-safe scheduling.
* **modular** - 20 toggleable modules share one config format, and `/setup` configures channels from Discord.
* **multi-loader** - ships a Bukkit plugin for Paper 26.1+, Folia, Spigot 26.1+, and Purpur (plus hybrid detection for Youer, Cardboard, Mohist, Arclight, and Magma), alongside native server-side Fabric, NeoForge, and Forge JARs for Minecraft 26.1 through 26.4.1 on Java 25+.
* **flexible storage** - YAML works without setup on plugins and mods; optional MySQL 8.0+ bundles Connector/J in the plugin JAR.
* **skin-aware** - webhooks and profile cards use SkinsRestorer on plugin servers when present, with Java and Bedrock fallbacks (`mc-heads.net` on native mods).
* **free and open source** - released under the Apache License 2.0 with full source code on GitHub.

### Also Included

* **Two-way chat and staff tools** - webhook chat bridge with reply quotes and clickable attachments, `/sc` staff chat, console streaming with an allowlisted `!` prefix, anti-raid lockdown, and command logging.
* **Tickets and linking** - private support channels with category dropdowns, persistent staff claims, 48-hour inactivity auto-close (`0` disables), and split Markdown transcripts; one-time link codes with optional `linking.required: false` enforcement.
* **Stats, profiles, and socials** - auto-updating server status and live stats embeds, paginated leaderboards, `/profile [player]` cards with NameMC links, player follow join DMs, voice-channel tab indicators, and anonymous `/confess` (off until `channels.confessions` is set).
* **Events and role sync** - Halloween (`10-31`) and Winter (`12-15` to `01-05`) mob hunts with opt-in cosmetics (`cosmetics.enabled: false`), yearly festival countdowns sending wishes to console and admins only, and bidirectional Discord to LuckPerms role sync (`mappings: []` by default).
* **Optional integrations** - plugin hooks for LuckPerms, SkinsRestorer, Floodgate, Geyser-Spigot, Onlysleep, and RedstoneReboot. `craftyai.enabled` ships `false` and requires an API key and endpoint.

For full command tables, permissions, and configuration details, see the [GitHub Wiki](https://github.com/DemonZ-Development/ZDiscord/wiki).

### Quick Start
1. Drop `ZDiscord-1.6.1.jar` into `plugins/` (Paper, Folia, Spigot, Purpur) or the matching `ZDiscord-<loader>-<mc>-1.6.1.jar` into `mods/` (Fabric, NeoForge, Forge on Java 25; Fabric requires Fabric Loader 0.18.4+ and Fabric API, and `26.1.2` covers `26.1`-`26.1.2`).
2. Start the server once to generate `config.yml` and `messages.yml` in `plugins/ZDiscord/` (plugins) or `config/zdiscord/` (mods).
3. In that `config.yml`, set `bot.token` (with Server Members and Message Content intents enabled in the Discord Developer Portal), `bot.guild-id`, and `channels.chat`, then restart.
4. Run `/setup` in Discord to assign the remaining channels and roles, or edit `config.yml` and run `/zdiscord reload`.

### Useful Links
For the latest jars and quick updates, head to [demonz.org](https://demonz.org).

Setup guides, commands, permissions, and developer API docs live on the [wiki](https://github.com/DemonZ-Development/ZDiscord/wiki).

If you hit a bug or have a feature request, [open an issue on GitHub](https://github.com/DemonZ-Development/ZDiscord/issues).

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)

Server hosting for this project is sponsored by [Nexeu Hosting](https://nexeu.zip).
