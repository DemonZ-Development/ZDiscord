<div align="center">

<img src="assets/banner-card.webp" alt="ZDiscord - Minecraft and Discord, connected" width="100%">

# ZDiscord

Discord integration for Minecraft servers.

[Releases](https://github.com/DemonZ-Development/ZDiscord/releases) · [Wiki](https://github.com/DemonZ-Development/ZDiscord/wiki) · [Issues](https://github.com/DemonZ-Development/ZDiscord/issues) · [Website](https://demonz.org)

</div>

---

## What it does

ZDiscord connects your Minecraft server to Discord. Chat flows both ways, players see server status without leaving Discord, and staff manage tickets from a dropdown panel.

## Why ZDiscord?

| | ZDiscord | DiscordSRV |
|---|---|---|
| **Slash commands** | Native JDA 6 slash commands + buttons | Bolted-on text commands |
| **Folia support** | Built-in regionized multithreading | No Folia support |
| **Modular design** | 20 toggleable modules | Chat bridge only |
| **Account linking** | One-time codes + role grants | Clunky multi-step process |
| **Ticket system** | Built-in dropdown panel with categories | Requires separate plugin |
| **Config migration** | Automatic schema upgrades | Manual editing |
| **Webhook handling** | Rate-limited queue with retry | Rate limit issues under load |
| **Message delivery** | Async with a bounded relay queue | Can drop messages |

## Features

- **Chat bridge** — Two-way chat between Minecraft and Discord. Webhooks display player heads as avatars. Linked players show their Discord name and avatar.
- **Server status** — One Discord message that auto-updates with player count, TPS, and memory usage.
- **Live stats panel** — A single auto-updating embed combining players online, performance, and the current top players.
- **Console streaming** — Server log lines forwarded to a Discord channel.
- **Account linking** — One-time codes link Discord and Minecraft accounts. Enforce link-to-join if you want.
- **Staff chat** — `/sc` toggles a staff-only channel bridged to Discord.
- **Tickets** — Players open private support channels via a Discord button or `/ticket`.
- **Leaderboards** — Kills, deaths, and playtime ranked via `/leaderboard`. Replies auto-refresh with live data; a panel channel updates itself continuously.
- **Event messages** — Joins, quits, deaths, and advancements posted to Discord.
- **Performance monitor** — TPS and memory tracked over time with configurable alerts.
- **Anti-raid** — Mass-join detection with optional automatic lockdown.
- **Command logger** — Watched and critical commands posted to a staff channel.
- **Voice status** — Linked players get a tab-list indicator while in a tracked Discord voice channel.
- **Reaction roles** — Map message reactions to Discord roles and in-game permissions.
- **Player profiles** — `/profile [player]` renders a rich embed with avatar, NameMC link, stats, and a follow button.
- **Follow system** — Follow players to get DM notifications when they join. `/following` and `/unfollow` manage subscriptions.
- **Anonymous confessions** — `/confess` posts to a dedicated channel with rate limiting and configurable appearance.
- **CraftyAI assistant** — Query your CraftyAI instance directly from Discord with `/crafty`, featuring private replies, role restrictions, and rate limits.
- **Setup wizard** — `/setup` configures channels from Discord with dropdowns and buttons.
- **DemonZ integrations** — Optional Onlysleep sleep/night messages and RedstoneReboot restart alerts share the events channel (or dedicated channels).
- **SkinsRestorer avatars** — Player cards and chat webhooks use the active restored skin when available, with safe Java/Bedrock fallbacks.
- **Halloween event** — A configurable seasonal mob hunt with personal points, standings, milestones, and finale rewards. Choose eligible worlds, mob types, game modes, and timezone. Optional titles, particles, and ambient sounds are disabled by default. Scores survive restarts; disable the entire event with `halloween.enabled: false`.
- **Winter event** — A second seasonal mob hunt running through the winter holidays (`winter.window-start` / `winter.window-end`, default `12-15` to `01-05`). Players collect snowflakes from eligible kills, with their own standings, live panel, milestones, countdown, and finale rewards. Toggle with `winter.enabled: false`.
- **Role sync** — Map Discord roles to LuckPerms groups in either direction (`role-sync.mappings`), with sync on link, join, Discord role changes, and an interval. An optional linked group is granted on link and removed on unlink. Requires LuckPerms for Minecraft group changes; manage with `/zdiscord roles`.
- **Festivals** — Configurable yearly festivals (Christmas, New Year, Halloween, Valentine's Day, St. Patrick's Day, April Fools' Day by default). A console countdown runs for the 30 days before each festival and stops after it. Event-day wishes go to the console, in-game admins, and the admin Discord channel only.
- **Minecraft 26.x and mod-loader support**: Built for Java Edition 26.1 through 26.4.1 on Paper, Folia, Spigot, and Purpur, with detection for hybrid servers (Youer, Cardboard, Mohist, Arclight, Magma) and Fabric, Quilt, NeoForge, and Forge. Runtime probing reports loader versions and loaded mod counts in `/zdiscord status`, `/zdiscord diagnostics`, `/zdiscord dump`, the startup banner, and the `ServerInfo` API model.
- **Rotating bot status** — `bot.activity.rotation` cycles through status lines on `bot.activity.rotation-interval-seconds` with `%online%` and `%max%` placeholders.
- **Multi-source update checks** — Version checks combine the DemonZ API and Modrinth and pick the newest release.
- **Extensible API** — New Bukkit events for chat bridging, unlinks, broadcasts, tickets, reloads, and bot ready, plus platform and module introspection through `ZDiscordAPI`.

Tickets close automatically after `tickets.auto-close-hours` without a message, including time spent offline. The check runs every minute; set the value to `0` to disable it. Staff claims are saved in the selected storage backend and survive restarts; another staff member cannot replace an existing claim. Closing or externally deleting a ticket clears its claim. Transcript exports include the latest message and page through all available history in chronological order, including attachment links and embed content. Large exports are split into upload-sized Markdown files. Deleted messages and expired attachment downloads cannot be recovered.

Configure reaction roles in `reaction-roles.mappings` using `message-id`, `emoji`, `role-id`, and optional `minecraft-permission` (`permission` is also accepted). Unicode and Discord custom emoji notation are supported. Minecraft permission changes require a linked account and LuckPerms. These entries override matching legacy `reaction_roles.yml` entries; configuration reloads apply additions and removals without copying config entries into that legacy file.

Discord attachments appear as individual clickable Minecraft links. `chat.attachment-text` can include `%filename%`. Status panels use `status.embed.title` and the configured color while healthy, with warning/critical/offline colors taking precedence. Join and quit embeds use their configured message templates, including `%player%`, `%online%`, `%previous_online%`, and `%max_players%`.

## Requirements

- Java 25 or newer
- Minecraft Java Edition 26.1 through 26.4.1
- Paper 26.1 or newer, Folia, Spigot 26.1 or newer, or Purpur 26.x
- Hybrid servers with Fabric, Quilt, NeoForge, or Forge mods (Youer, Cardboard, Mohist, Arclight, Magma) are detected and supported for the plugin's Bukkit features
- A Discord bot token with **Server Members** and **Message Content** intents enabled
- MySQL 8.0 or newer when using the optional MySQL storage backend (the JDBC driver is bundled)

## Installation

1. Download `ZDiscord-1.6.1.jar` for Bukkit servers, or the matching `ZDiscord-<loader>-<mc>-1.6.1.jar` for native Fabric, NeoForge, or Forge servers, from the [Releases](https://github.com/DemonZ-Development/ZDiscord/releases) page.
2. Place the JAR in `plugins/` (Paper, Folia, Spigot, Purpur) or `mods/` (Fabric, NeoForge, Forge).
3. Start the server once to generate the default `config.yml` and `messages.yml`.
4. Open `plugins/ZDiscord/config.yml` (or `config/zdiscord/config.yml` on Fabric, NeoForge, and Forge) and set:
   - `bot.token` — your bot token
   - `bot.guild-id` — your Discord server ID
   - `channels.chat` — the channel ID for chat bridge
5. Restart the server.
6. Run `/setup` in Discord to configure the remaining channels.

## Configuration

All configuration lives in `plugins/ZDiscord/config.yml` on plugin servers and `config/zdiscord/config.yml` on native mod servers. Summary of major sections:

| Section | Purpose |
|---|---|
| `storage` | YAML or MySQL backend for persistent data |
| `bot` | Bot token, activity, and target guild |
| `channels` | Discord channel IDs for each module |
| `chat` | Chat bridge formatting and webhook options |
| `events` | Join, quit, death, and advancement messages |
| `status` | Server status embed |
| `leaderboard` | Tracked stats and top count |
| `linking` | Account linking, optional enforcement, and reward commands |
| `anti-raid` | Mass-join thresholds and lockdown behaviour |
| `performance` | TPS and memory alert thresholds |
| `tickets` | Categories, panel appearance, support roles |
| `confessions` | Confession channel, cooldown, and color |
| `halloween` | Seasonal calendar, hunting rules, cosmetics, broadcasts, standings, and rewards |
| `winter` | Winter seasonal calendar, snowflake hunt rules, cosmetics, broadcasts, standings, and rewards |
| `role-sync` | Discord role to LuckPerms group mappings, linked group, and sync triggers |
| `festivals` | Festival list, countdown window, admin channel, and admin permission |
| `follow` | Enable/disable follow features |
| `command-logger` | Watched and critical commands |
| `staff-chat`, `voice-status` | Staff chat bridge and voice status indicator |
| `misc` | Update checks, invite link, console role |
| `integrations` | Optional Onlysleep and RedstoneReboot message bridges |

User-facing strings live in `messages.yml`. They accept `&` colour codes and the `%prefix%` placeholder.

### Halloween event

Set `halloween.enabled: false` to disable the entire seasonal module, then run `/zdiscord reload`. Existing scores are retained while disabled. When enabled, the event runs only between `window-start` and `window-end` (`MM-DD`, both inclusive). A date range can span New Year. Set `timezone` to `server` or an IANA name such as `Europe/London` so the calendar follows your community's timezone.

The default hunt counts hostile mobs and bosses killed by players outside Creative and Spectator mode. PvP never awards points. Use `hunting.worlds` to restrict worlds and `hunting.mob-types` to choose exact Bukkit entity types; empty lists use the defaults. Spawner mobs are excluded unless `hunting.count-spawner-mobs` is enabled. Normal eligible mobs award one point, while bosses award `boss-multiplier` points. Scores and milestone thresholds are measured in points.

The default style uses an orange Discord accent (`halloween.color: "#E67E22"`), concise headings, and numbered standings. Customize Minecraft greetings, titles, broadcasts, command replies, and Discord templates through the `halloween-*` entries in `messages.yml`. Set `cosmetics.enabled: true` to opt into a join title, ambient sound, and milestone particles. Titles and milestone effects have independent switches; sound, volume, pitch, particle type, and particle count are configurable.

Discord announcements use `halloween.channel`, falling back to `channels.events`. The Discord connection is optional for the Minecraft hunt. `announce-open`, `announce-finale`, `countdown.enabled`, and `live-panel.enabled` control those features separately. `countdown.days: 0` disables the countdown. `broadcasts.enabled: false` silences public Minecraft announcements while keeping Discord announcements and private join greetings available. `greet-players: false` disables greeting text; opted-in cosmetics are controlled separately. Standings use `top-n`, capped at 25 entries.

At the end of the window, `rewards.winner` console commands apply to first place, and `rewards.participant` commands apply to every player with a positive score, including the winner. Both support `%player%` and `%uuid%`. Empty command lists disable payouts.

Finale markers prevent repeated payouts after ordinary reloads and graceful restarts, including recovery after the server was offline at the end of the hunt. Storage writes are buffered, so an abrupt process crash cannot guarantee atomic persistence of both the claim marker and external reward commands.

Players can use `/zdiscord halloween` to see the event's state, date, and their own score, or `/zdiscord halloween top` for standings. `zdiscord.halloween` is granted to players by default. The commands also work from the server console, which omits a personal score.

### Winter event

The winter event mirrors the Halloween hunt with its own `winter.*` configuration section, messages, scores, and rewards. It is active by default from `12-15` through `01-05`, wrapping across New Year, so December 15 falls inside the window. Set `winter.enabled: false` to disable the module while keeping recorded snowflake totals.

Configuration follows the same shape as `halloween`: `winter.window-start` and `winter.window-end` (`MM-DD`, inclusive), `winter.timezone`, `winter.channel` (falling back to `channels.events`), `winter.hunting.*`, `winter.cosmetics.*` (opt-in), `winter.countdown.*`, `winter.live-panel.*`, `winter.milestones`, `winter.boss-multiplier`, `winter.top-n`, and `winter.rewards.winner` / `participant`. Messages use the `winter-*` keys in `messages.yml`. Players check their snowflakes with `/zdiscord winter`, standings with `/zdiscord winter top`, and Discord users can run `/winter`.

The default palette is blue (`winter.color: "#3498DB"`) with `SNOWFLAKE` particles and `BLOCK_SNOW_PLACE` sound for opted-in cosmetics.

### Role sync

Role sync connects Discord roles with LuckPerms groups for linked players. Add mappings under `role-sync.mappings`, each with `discord-role-id`, `luckperms-group`, and a `direction` of `discord-to-minecraft` (the default), `minecraft-to-discord`, or `both`. Sync runs when a player links, joins the server, changes a mapped Discord role, or on the interval in `role-sync.sync-interval-seconds` (0 disables interval sync). Set `role-sync.linked-group` to grant every linked player a LuckPerms group automatically; `remove-on-unlink` controls whether synced groups and Discord roles are removed when a player unlinks. Minecraft group changes need LuckPerms installed; without it the module logs one warning and Discord-to-Minecraft mappings stay inert.

Run `/zdiscord roles` for status, `/zdiscord roles list` to review mappings, and `/zdiscord roles sync [player]` to queue a sync (permission `zdiscord.roles`, granted to operators by default).

### Festivals

Festivals are yearly `MM-DD` dates in `festivals.events`, each with an `id`, `name`, `date`, and `wish`. The defaults are Christmas (12-25), New Year (01-01), Halloween (10-31), Valentine's Day (02-14), St. Patrick's Day (03-17), and April Fools' Day (04-01) — add, rename, or remove entries freely, then run `/zdiscord reload`.

A countdown appears in the console once per day during the `festivals.countdown-days` window before each festival (30 days by default) and stops after the festival day. On the festival day itself, the wish is posted once to the console, sent in-game only to players with `festivals.admin-permission` (default `zdiscord.admin`), and posted to the admin Discord channel from `festivals.admin-channel` (falling back to `channels.admin`, then `staff-chat.channel`). Wishes are never broadcast to every player. Admins who join later on the festival day receive the wish on join.

`/zdiscord festivals` lists the next festival and every configured date with its countdown state; `/zdiscord festivals <id>` shows one festival. Discord users can run `/festivals` for the same list. Set `festivals.enabled: false` to disable the module, or `festivals.timezone` to an IANA name so dates follow your community instead of the server clock.

## Native mod builds (Fabric, NeoForge, and Forge)

Besides the Bukkit plugin, ZDiscord ships server-side mods for dedicated modded servers without Bukkit:

- **Fabric**: `ZDiscord-fabric-<mc>-<version>.jar` for `26.1.2` (covers `26.1`, `26.1.1`, and `26.1.2`), `26.2`, `26.3`, `26.4`, and `26.4.1` (Fabric Loader 0.18.4+, Fabric API required), Java 25.
- **NeoForge**: `ZDiscord-neoforge-<mc>-<version>.jar` for `26.1`, `26.1.1`, `26.1.2`, `26.2`, `26.3`, `26.4`, and `26.4.1`, Java 25.
- **Forge**: `ZDiscord-forge-<mc>-<version>.jar` for `26.1` (Forge 62), `26.1.1` (Forge 63), `26.1.2` (Forge 64), `26.2` (Forge 65), `26.3` (Forge 66), `26.4` (Forge 67), and `26.4.1` (Forge 68), Java 25.

Drop the matching jar into the server's `mods/` folder. Configuration lives in `config/zdiscord/config.yml` with the same keys and format as the plugin (including automatic v18 migration), plus `messages.yml` and a `data/` folder using the same storage filenames, so linked accounts and counters carry over when moving between the plugin and a mod build.

All three loaders include parity with the plugin: two-way chat bridge with webhook avatars, reply quotes, and clickable attachments; server status, performance, and live-stats auto-updating embeds; paginated leaderboards with live refresh; support tickets with dropdown categories, claims, inactivity auto-close, and Markdown transcripts; staff chat (`/sc`, `/staffchat`); anonymous confessions (`/confess`); console streaming and allowlisted `!` commands; anti-raid lockdown; command logging; player profiles and join-DM follow notifications; reaction roles; voice status tab-list indicators; CraftyAI (`/crafty`); Discord `/setup` wizard; Halloween and Winter seasonal hunts with optional cosmetics; Discord to LuckPerms role sync; festival countdowns and admin-only wishes; update checks scoped to the loader and Minecraft version on both DemonZ and Modrinth APIs; all 18 Discord slash commands; and all in-game commands (`/zdiscord` / `/zd`, `/link`, `/discord`, `/sc`, `/confess`). Admin commands require operator level 2 or higher.

Note: `storage.type: mysql` and the optional Bukkit-only Onlysleep/RedstoneReboot/SkinsRestorer hooks remain plugin features; the native mods use YAML storage with identical filenames and `mc-heads.net` avatar fallbacks.

## Commands

### In-game

| Command | Permission | Description |
|---|---|---|
| `/zdiscord reload` | `zdiscord.admin` | Reload configuration |
| `/zdiscord status` | `zdiscord.admin` | Show bot and platform status |
| `/zdiscord diagnostics` | `zdiscord.admin` | Show storage, Discord, skin, platform, and module health |
| `/zdiscord link` / `/link` | `zdiscord.link` | Generate a link code |
| `/zdiscord unlink [player]` | `zdiscord.link` / `zdiscord.admin` | Unlink your account, or another player's |
| `/zdiscord embed <title> <description>` | `zdiscord.embed` | Send a custom embed |
| `/zdiscord ticket <subject>` | `zdiscord.ticket` | Open a support ticket |
| `/zdiscord halloween [status\|top]` | `zdiscord.halloween` | Show the event state, personal points, or standings |
| `/zdiscord winter [status\|top]` | `zdiscord.winter` | Show the winter event state, snowflakes, or standings |
| `/zdiscord festivals [status\|<festival>]` | `zdiscord.festivals` | Show festival countdowns and dates |
| `/zdiscord roles [status\|list\|sync [player]]` | `zdiscord.roles` | Show or run Discord to LuckPerms role sync |
| `/zdiscord panel` | `zdiscord.admin` | (Re)post the ticket panel |
| `/zdiscord lockdown` | `zdiscord.admin` | Toggle anti-raid lockdown |
| `/zdiscord update [check\|dismiss]` | `zdiscord.admin` | Manual update check / dismiss banner |
| `/zdiscord dump` | `zdiscord.admin` | Write a diagnostics file |
| `/discord` | `zdiscord.discord` | Show the Discord invite link |
| `/sc [message]` | `zdiscord.staffchat` | Send to staff chat (toggle with no message) |
| `/confess <message>` | `zdiscord.confess` | Post an anonymous confession |

### Discord slash commands

| Command | Description |
|---|---|
| `/status` | Server status |
| `/players` | Online players |
| `/tps` | Server performance |
| `/link <code>` | Link a Discord account to a Minecraft account |
| `/unlink` | Unlink your Discord account from Minecraft |
| `/ticket <subject>` | Open a support ticket |
| `/panel` | (Re)post the ticket panel (admin) |
| `/leaderboard <stat>` | View kills, deaths, or playtime leaderboard |
| `/profile [player]` | Player profile card with stats and follow button |
| `/seen <player>` | Quick last-seen lookup |
| `/following` | List players you follow |
| `/unfollow <player>` | Stop following a player |
| `/confess <message>` | Post an anonymous confession |
| `/halloween` | Halloween event status and current standings |
| `/winter` | Winter event status and current standings |
| `/festivals` | Upcoming festival countdowns |
| `/crafty <question>` | Ask a question via CraftyAI |
| `/setup` | Open the setup wizard |

## Building

```bash
git clone https://github.com/DemonZ-Development/ZDiscord.git
cd ZDiscord
mvn clean package
```

The shaded JAR is written to `target/ZDiscord-1.6.1.jar`.

Native mod builds are Gradle projects under `mods/`:

```bash
cd mods
./gradlew -PmcVersion=26.1.2 :common:test :fabric:build :neoforge:build :forge:build
./gradlew -PmcVersion=26.1 :neoforge:build :forge:build
./gradlew -PmcVersion=26.1.1 :neoforge:build :forge:build
./gradlew -PmcVersion=26.2 :fabric:build :neoforge:build :forge:build
./gradlew -PmcVersion=26.3 :fabric:build :neoforge:build :forge:build
./gradlew -PmcVersion=26.4 :fabric:build :neoforge:build :forge:build
./gradlew -PmcVersion=26.4.1 :fabric:build :neoforge:build :forge:build
```

This writes 19 mod JARs across `26.1` through `26.4.1` into each loader project's `build/libs/` folder. The loader-agnostic core lives in `mods/common`, the shared Minecraft layer (with `mc261` and `mc264` shims for `26.1`-`26.3` vs `26.4+` APIs) in `mods/shared`, and each loader's entrypoint and event wiring in `mods/fabric`, `mods/neoforge`, and `mods/forge`.

## Developer API

Other Bukkit plugins can obtain `ZDiscordAPI` through Bukkit's services manager
or `ZDiscordProvider.get()`. The API queues plain messages and rich `EmbedData`
objects to any configured Discord channel path, reports server platform details
through `getServerInfo()` (software, Minecraft and Java versions, mod loaders,
hybrid flag), lists active modules with `getActiveModules()`, unlinks accounts
with `unlinkAccount(UUID)`, and broadcasts to Minecraft with
`broadcastToMinecraft(String)`. ZDiscord itself uses the same Discord connection
for the optional Onlysleep and RedstoneReboot bridges.

Bukkit events in `dev.demonz.zdiscord.api.events`:

- `ZDiscordPlayerLinkEvent` — account linked or unlinked.
- `ZDiscordAccountUnlinkEvent` — account unlinked.
- `ZDiscordStatUpdateEvent` — a leaderboard stat is about to change (cancellable).
- `ZDiscordChatEvent` — chat moving in either direction between Minecraft and Discord (cancellable, message editable).
- `ZDiscordBroadcastEvent` — a broadcast from the API to Minecraft (cancellable, message editable).
- `ZDiscordTicketEvent` — ticket opened or closed.
- `ZDiscordReloadEvent` — configuration reloaded.
- `ZDiscordReadyEvent` — Discord bot connected and ready.
- `ZDiscordFollowEvent` — a player followed or unfollowed another.

## License

Apache License 2.0 — see [LICENSE](LICENSE).

Made by [**DemonZ Development**](https://demonz.org)

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)

Server hosting for this project is sponsored by [Nexeu Hosting](https://nexeu.zip).
