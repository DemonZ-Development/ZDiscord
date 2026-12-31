# Changelog

All notable changes to ZDiscord are documented here.

## [1.6.1] - 2026-12-31

### Fixed
- Fixed a classpath resource collision on Fabric (and shared classloader mod environments) where bundled root `/config.yml` and `/messages.yml` could be shadowed by another mod such as Floodgate, causing ZDiscord to copy Floodgate's `config.yml` into `config/zdiscord/config.yml` and stamp `config-version: 18` onto it. Native mod builds (Fabric, NeoForge, and Forge) now package and load defaults from `/dev/demonz/zdiscord/defaults/config.yml` and `/dev/demonz/zdiscord/defaults/messages.yml` with no root `config.yml` or `messages.yml` in the mod JARs (the Bukkit plugin JAR layout is unchanged).
- Added automatic recovery for servers upgrading from `1.6.0` with a collided Floodgate config in `config/zdiscord/config.yml`: when the file contains `key-file-name`, `player-link`, and a `disconnect` map without `bot` or `channels`, ZDiscord backs it up to `config.yml.bak` and restores its default `config.yml`.
- Logged warnings when bundled default mod `config.yml` or `messages.yml` resources cannot be loaded.
- Added unit tests covering namespaced mod resource loading and recovery from a Floodgate-collided `config.yml`.

### Changed
- Clarified installation and configuration paths in `README.md`, `marketplaces/modrinth.md`, and `marketplaces/curseforge.md` so plugin servers (`plugins/ZDiscord/config.yml`) and native mod servers (`config/zdiscord/config.yml`, including Fabric `26.1.2` covering `26.1`-`26.1.2` and `channels.chat` setup) are listed explicitly.

## [1.6.0] - 2026-12-20

### Added
- **Minecraft Java Edition 26.x support (up to 26.4.1)**: Built and tested against Paper `26.4.1.build.77-alpha` and Spigot `26.4.1-R0.1-SNAPSHOT` on Java 25, supporting Java Edition 26.1 through 26.4.1 with `api-version: '26.1'`.
- **Native Fabric, NeoForge, and Forge mod builds (full 26.x)**: Server-side mods cover Minecraft `26.1`, `26.1.1`, `26.1.2`, `26.2`, `26.3`, `26.4`, and `26.4.1` without Bukkit (5 Fabric JARs where `26.1.2` covers `26.1`-`26.1.2`, 7 NeoForge JARs, and 7 Forge JARs for Forge 62 through 68). They share 16 pure-Java plugin helpers (`PanelMessage`, `TicketTranscript`, `TicketTranscriptService`, `TicketCounts`, `TicketState`, `FollowerStore`, `HalloweenHunt`, `HalloweenWindow`, `HalloweenEasterEgg`, `FestivalCalendar`, `LuckPermsBridge`, `ModLoaderRuntime`, `PlaytimeTracker`, `HeadUtil`, `SerialTaskQueue`, `StorageManager`), a loader-agnostic core, and a shared Minecraft layer with `mc261` and `mc264` compatibility shims for `ParseResults` vs `ParseBox.Result` and `DisplayInfo.getTitle()` vs `title()`. All three loaders ship all 20 modules, all 18 Discord slash commands, and all in-game commands (`/zdiscord` / `/zd`, `/link`, `/discord`, `/sc`, `/confess`), including webhook avatars, reply quotes, clickable attachments, live Fabric advancement detection via mixin, pre-login link and anti-raid enforcement, tickets with transcripts, leaderboards, live stats, status and performance panels, staff chat with chat cancellation, confessions, console streaming, command logger, voice status, reaction roles, CraftyAI, `/setup` wizard, Halloween and Winter hunts, role sync, and festival countdowns.
- **Mod-loader and hybrid server support**: `ServerPlatform` detects Paper, Folia, Purpur, Spigot, and hybrid software (Youer, Cardboard, Mohist, Arclight, Magma) alongside Fabric, Quilt, NeoForge, and Forge class presence.
- **Runtime mod-loader inspection**: ZDiscord probes Fabric, Quilt, NeoForge, and Forge at runtime (reflectively, including Forge 67/68 static `ModList.getMods()`), showing loader versions and loaded mod counts in startup logs, `/zdiscord status`, `/zdiscord diagnostics`, `/zdiscord dump`, and `ServerInfo.getLoaderVersions()` / `getLoadedMods()` / `isModLoaded(String)`.
- **Discord to LuckPerms role sync**: New `role-sync` module maps Discord roles to LuckPerms groups (`discord-to-minecraft`, `minecraft-to-discord`, or `both`), syncs on link, join, Discord role changes, and on an interval, grants an optional linked group (`role-sync.linked-group`), and removes synced groups or roles on unlink when `remove-on-unlink` is enabled. Manage it with `/zdiscord roles [status|list|sync [player]]` (permission `zdiscord.roles`).
- **Festival countdowns and wishes**: New `festivals` module ships a configurable event list (Christmas, New Year, Halloween, Valentine's Day, St. Patrick's Day, and April Fools' Day by default). Console countdowns run for 30 days before each festival (`festivals.countdown-days`) and stop after the festival day. On the festival day, wishes go to the console, in-game admins (`festivals.admin-permission`), and the admin Discord channel (`festivals.admin-channel`, falling back to `channels.admin`, then `staff-chat.channel`). Check dates with `/zdiscord festivals [status|<festival>]` or Discord `/festivals`.
- **Winter seasonal event**: A configurable snowflake mob hunt mirroring the Halloween event with its own `winter.*` settings, `winter-*` messages, and separate scores. Active by default from December 15 through January 5 (`winter.window-start: "12-15"`, `winter.window-end: "01-05"`), with countdown, opening and finale announcements, live standings panel, milestones, opt-in cosmetics, and winner/participant rewards.
- In-game `/zdiscord winter [status|top]` with permission `zdiscord.winter`, and Discord `/winter` slash command.
- `/zdiscord unlink [player]` and Discord `/unlink` account unlinking.
- Rotating Discord bot activity through `bot.activity.rotation` and `bot.activity.rotation-interval-seconds`.
- New API events: `ZDiscordAccountUnlinkEvent`, `ZDiscordChatEvent` (cancellable, editable both directions), `ZDiscordBroadcastEvent` (cancellable, editable), `ZDiscordTicketEvent`, `ZDiscordReloadEvent`, and `ZDiscordReadyEvent`.
- API methods and model: `getServerInfo()` returning `ServerInfo`, `getActiveModules()`, `unlinkAccount(UUID)`, and `broadcastToMinecraft(String)`.
- Seasonal hunt infrastructure accepts configurable stat/marker prefixes and configuration sections, and `SoundUtil` resolves sound names through the registry instead of deprecated enum lookups.

### Changed
- Configuration schema version bumped to 18. Migration preserves existing values and adds `winter`, activity rotation, `role-sync`, and `festivals` defaults automatically on startup or `/zdiscord reload`.
- Startup banner has 20 module slots and displays detected server software, Minecraft version, Java major version, and mod loaders.
- Update checks query both the DemonZ API (`current_version`, `platform`, `mc`, `channel`) and Modrinth (`loaders`, `game_versions`) and pick the newer compatible release.
- Minimum runtime requirements are now Java 25 and Minecraft Java Edition 26.1 through 26.4.1 (drops Minecraft 1.20 through 1.21.11).
- Halloween sound configuration accepts normalized sound names such as `block.snow.place` or `minecraft:ambient.cave`.
- GitHub Actions builds and tests the plugin plus all 19 Fabric, NeoForge, and Forge JARs across Minecraft `26.1` through `26.4.1` and attaches all 20 JARs with SHA-256 checksums on tagged releases.

### Fixed
- Mod advancement handling now sends non-recipe advancements and badges server-first or rare unlocks instead of dropping common advancements.
- Mod Discord-to-Minecraft chat relay no longer logs a duplicate `[Discord]` line to the server console.
- Mod gateway ready handling now runs on the scheduler pool instead of blocking JDA's WebSocket thread during `LOADING_SUBSYSTEMS`, and `BotManager.isConnecting()` suppresses false `Failed to connect to Discord` errors when JDA finishes connecting in the background.
- Mod seasonal hunt messages match all bundled `halloween-*` and `winter-*` keys in `messages.yml`, and `/zdiscord embed` strips outer quotes around descriptions.
- Plugin death embeds include a consistent `Player Died` title matching the native mod embeds.
- Replaced the removed `Sound.valueOf` enum lookup in the Halloween module with registry-backed resolution so Minecraft 26.x sound lookup works without deprecation warnings.
- `ModLoaderRuntime` falls back to static `ModList.getMods()` for Forge 62 through 68 where `ModList.get()` is absent.
- Seasonal event startup logs format dates as `MM-DD` (for example `12-15 to 01-05`) instead of `MonthDay.toString()` (`--12-15 to --01-05`).
- Added per-version `pack.mcmeta` resources to the Forge JARs, clearing the `Could not find resource pack` startup warning across Forge 62 through 68.
- Excluded transitive `slf4j-api` from `:common` and `JDA` inside `:neoforge` so NeoForge builds honor Minecraft's strict `slf4j-api` version pins.
- Marked `mods/gradlew` executable (`100755`) in Git.

## [1.5.0] - 2026-10-11

### Added
- **Halloween seasonal event** — A configurable seasonal mob hunt with customizable date window (`halloween.window-start` / `halloween.window-end`), mob kill tracking, point scoring, and finale rewards. PvP kills are excluded.
- In-game `/zdiscord halloween [status|top]` displays event dates, personal points, and standings with the default player permission `zdiscord.halloween`.
- Discord `/halloween` slash command displays event state, standings, and countdown.
- Daily countdown announcements in Discord and Minecraft broadcasts leading up to the event opening.
- Live standings embed panel auto-updating during the event window.
- Milestone announcements when players reach configured point thresholds, with boss multiplier bonuses for dragons, withers, and elder guardians.
- Configurable event timezone, eligible worlds and mob types, excluded game modes, and spawner-mob filtering.
- Optional Halloween join titles, ambient sounds, and milestone particles with separate appearance controls (cosmetics require explicit opt-in).
- Independent switches for opening announcements and public Minecraft broadcasts.
- Automatic ticket inactivity closure, persistent exclusive staff claims, and complete paginated transcripts with chronological attachments and embed records.

### Changed
- Configuration schema version bumped to 16; existing settings are preserved while new defaults are materialized.
- Startup banner counts 17 modules, including the seasonal event.
- Halloween messages and displays use concise text, orange accents, and numbered standings; all in-game text customizable via `messages.yml`.
- Seasonal progress is described as points to reflect boss bonuses; Discord standings capped at 25 entries.
- Removed empty internal lifecycle hooks, unused message templates and status fields, obsolete ticket-count writes, and decorative emoji.

### Fixed
- Setup dropdowns and modals check administrator permissions in the configured guild; category IDs, colors, and limits are validated.
- Reloads unregister command-log listeners, cancel console and lockdown timers, and reconcile public API settings.
- Shutdown drains Discord callbacks before closing storage and prevents late bot reconnects.
- Paper staff-chat toggles relay each message once, namespaced sensitive commands redact arguments, and Discord console works when the chat channel is unset.
- Shaded SLF4J providers are discovered through the plugin classloader, and turning off log suppression restores normal library logging.
- Text conversion preserves literal ampersands and strips hex colors correctly. Slash profile, seen, and following titles honor message settings; update checks avoid duplicate notices and tolerate oversized version numbers.
- Ticket controls validate the configured guild and tracked channel; failed interaction acknowledgements or deletion requests release the closing guard for retry.
- Required account linking supplies a code in the rejected login message. Each Minecraft account has one pending code, and relinking keeps both account directions consistent.
- Concurrent playtime flushes claim each interval once, preserving fractional seconds. Leaderboard updates persist in the same order as accepted changes.
- Stored follows are available before a player joins; reloads and the public follower API preserve accepted buffered writes.
- Configuration reloads and Discord setup reconcile enabled modules, refresh channel settings, and replace repeating panel timers. Local linking and statistics also initialize without Discord.
- Discord panels serialize creation, ignore stale callbacks, and replace messages only when Discord confirms deletion.
- Ticket interactions defer before channel creation. Atomic reservations enforce linked-account limits, private channels explicitly grant bot access, and slots are released only after confirmed deletion.
- MySQL schema failures close the connection pool and select YAML fallback instead of reporting a working database.
- Discord REST/callback workers drain before Paper closes the plugin classloader. Disabled-plugin database cleanup avoids rejected scheduler tasks, and concurrent ticket welcomes display their own ticket number.
- Link/follow event threading matches the caller. Join/follower database lookups run off the game thread, and delayed welcome messages use the player scheduler.
- Update notifications use Spigot-compatible clickable components. Advancement embeds use display titles, and quit embeds show the correct online-player count.
- Discord attachments carry clickable Minecraft URLs using the Spigot component API.
- Minecraft seasonal scoring and commands remain available without a connected Discord bot.
- Creative, Spectator, passive-mob, and spawner kills are excluded from the default hunt.
- Actual mob deaths and boss bonuses contribute to the hunt, including milestones crossed by a multi-point kill.
- Event reloads retire old panel loops, preserve in-flight panel creation, and retain scores and reward claims across the master switch.
- Late and offline finale checks recover the recorded event, and winner rewards apply to first place only.
- MySQL write ordering prevents stale score writes from replacing newer values; shutdown drains pending writes before closing the pool.

## [1.4.2] - 2026-10-05

### Added
- Added standalone `/link` in-game command as a direct shortcut for `/zdiscord link`.
- Added `chat.enabled` boolean option in `config.yml` to allow toggling the chat bridge without clearing the configured channel ID.

### Changed
- Configuration schema version bumped to 13.
- In-game `/zdiscord` help and tab completion now filter subcommands based on player permissions.

### Fixed
- Fixed `/zdiscord link` permission check blocking players without `zdiscord.admin` from generating account linking codes.
- Fixed playtime leaderboard stats not updating while players remain connected online. Active session playtime is now flushed periodically and on server reload/shutdown.
- Fixed stale leaderboard cached rankings when clicking the Discord refresh button or when stats are updated.

## [1.4.1] - 2026-10-03

### Added
- A secret Halloween easter egg was added.

## [1.4.0] - 2026-09-22

### Added
- Optional CraftyAI integration via `/crafty` slash command for asking questions from Discord with private replies, rate limiting, and role/channel allowlists.

### Changed
- Configuration schema version bumped to 12.
- Updated official website links to demonz.org.

### Fixed
- Fixed an infinite loop in `LeaderboardModule` that could freeze the server thread when recording stats for a player without prior entries.

## [1.3.1] - 2026-08-30

### Fixed
- The startup banner now derives its module total from all 16 current modules, including Live Stats, Confession, and the Onlysleep/RedstoneReboot integration bridge.

### Changed
- Completed a maintainability pass across configuration, storage, Discord bridge, module, and utility code while preserving public API documentation and runtime behavior.
- Added regression coverage for startup module accounting.

## [1.3.0] - 2026-08-30

### Added
- Real profile pictures. If SkinsRestorer is installed, `/profile` cards and leaderboard thumbnails use the player's actual skin instead of the default Steve/Alex head. Set `profile.skin-restorer` to `false` to disable.
- Discord replies are now quoted in Minecraft chat. Replying to a bridged message shows a short "Replying to X: ..." line above it, so it's clear what the message is answering. See `chat.show-replies`, `chat.reply-format`, `chat.reply-preview-length`.
- More console logging: account links/unlinks, ticket open/close, and a shutdown summary with storage flush confirmation.
- `SkinsRestorer` listed as a soft dependency in `plugin.yml`.
- `/zdiscord diagnostics` — a read-only health check in-game: storage backend and unflushed writes, Discord ping, active webhooks, SkinsRestorer/Geyser detection with Bedrock player count, and module states.
- **Live stats panel** — one combined embed that refreshes itself in a channel: players online (with names), TPS, memory, top kills, most playtime, and most followed. Enable it with `live-stats.channel` in config.yml; refresh rate via `live-stats.update-interval`.
- **Self-refreshing `/leaderboard` replies** — command responses now re-edit themselves with fresh data every `leaderboard.auto-refresh-seconds` (default 60s, 0 disables) and follow you when you page or switch stats. They stop after 30 minutes or if the message is deleted.
- `logging.debug: false` in config.yml — one switch for troubleshooting. Turns every log category to DEBUG, unsuppresses JDA/Hikari connection logs, and applies live via `/zdiscord reload` (previously logging changes needed a restart). `/zdiscord diagnostics` shows whether it's on.
- Geyser/Floodgate awareness for avatars. Bedrock players get name-based mc-heads heads when SkinsRestorer has no skin for them instead of a guaranteed-broken UUID URL. `chat.avatar-url` now also accepts `"auto"` (the new default) which picks the best source per player; custom `%uuid%`/`%name%` formats still work everywhere.
- The "Most Followed Players" leaderboard panel now reads follower counts from storage, so players who haven't joined since the last restart no longer disappear from it.
- Ticket channels store their owner in the channel topic, so closing a ticket always frees the right person's ticket slot.
- Optional Onlysleep and RedstoneReboot bridges forward sleep/night and restart messages through ZDiscord's existing bot connection. Each can use a dedicated channel or fall back to `channels.events`.
- The public API can queue plain messages and `EmbedData` objects to configured Discord channels.

### Changed
- `config-version` bumped to 11 so existing configs pick up all avatar, logging, live-stats, reply, and integration keys. Untouched `chat.avatar-url` defaults are migrated to `"auto"` automatically.
- JDA updated from 5.2.1 to 6.5.0 for current Discord API behavior and 2026 permission changes; SLF4J updated/aligned to 2.0.18 and relocated inside the plugin JAR.
- MySQL connections encrypt by default (`use-ssl: true`) but no longer demand a CA-signed certificate; set `storage.mysql.ssl-verify-certificate: true` if yours has one. The official Connector/J driver is now bundled and relocated, so MySQL 8+ storage works on a clean server without another plugin supplying a driver.
- Stat-update events (`ZDiscordStatUpdateEvent`) fire before the value lands and cancelling one no longer rolls back increments that raced with it.
- `/zdiscord embed` reports "bot not connected" instead of throwing when startup failed.

### Fixed
- Emoji shortcodes (`:green_circle:` etc.) showed as raw text in every embed - Discord only renders shortcodes in plain messages, not embed titles/fields/footers. All ~80 usages across panels, cards, tickets, and status embeds now use real Unicode emoji, which render everywhere. (config-version 10)
- YAML storage could silently drop writes: a save landing between the flusher's file snapshot and its dirty-flag reset was lost until restart. Dirty flags now live under the same lock as the save itself.
- Pending MySQL writes queued during shutdown ran anyway instead of being cancelled with the scheduler teardown.
- `/ticket` from Discord no longer blocks JDA's gateway thread during channel creation (chat relay froze while tickets were being made).
- `/players` and the status embed no longer risk a `ConcurrentModificationException` when someone joins or leaves mid-refresh; the status panel just skips the player list that tick.
- Two simultaneous first messages in a channel can't create duplicate "ZChat" webhooks anymore (orphans count against Discord's 10-webhook channel cap).
- Unlinking no longer clears the reverse lookup when legacy data maps several players to one Discord ID - the other linked player keeps working.
- Startup gives up on a stuck Discord connection after 15 seconds instead of hanging the server enable phase forever.
- Transcript button on a fresh empty ticket replies with a friendly message instead of an exception.
- Numbers formatted into URLs and embeds (TPS, memory, K/D, avatar URLs) now use locale-independent formatting, so servers running under digit-substituting locales don't produce broken image links.
- Skin cache is bounded (~2048 entries) so very large servers don't accumulate entries forever; confession/follow cooldown maps evict expired entries too.
- SkinsRestorer's overloaded texture helper is resolved by its `SkinProperty` parameter, avoiding a runtime mismatch with the `String` overload.
- Release automation publishes only the shaded runtime JAR and now runs from immutable `v*` tags instead of every push to `main`.
- Discord console commands keep a hard denylist even when a custom allowlist is configured; shutdown, permission escalation, arbitrary command execution, and plugin reload commands cannot be enabled remotely.
- Minecraft chat cannot trigger Discord `@everyone`, `@here`, or role/user mentions, and console/webhook buffers now have hard memory bounds under message floods.

- Ticket numbering no longer resets to #1 after a restart (the counter was written as a string and read back as 0).
- ZDiscord no longer crashes at startup if the server console can't display unicode; the startup banner and console messages are ASCII-safe.
- `status.embed.color` is honored again; it was silently ignored during the rewrite.
- TPS reading falls back to a flat 20.0 on old Spigot builds instead of breaking the embed.

## [1.2.0] - 2026-06-16

### Added
- Developer API (`ZDiscordAPI`, `ZDiscordProvider`, Bukkit events) for third-party plugins.
- Interactive leaderboards with medals, head thumbnails, pagination, and stat-switcher dropdown.
- Auto-updating leaderboard panel in a configurable channel.
- Centralized logger (`ZLogger`) with 9 categories, 6 levels, compact format.
- `/profile [player]` — player card with avatar, NameMC link, stats, and follow button.
- `/seen <player]` — last-seen lookup with online status, playtime, sessions.
- `/following` and `/unfollow <player>` — manage follow subscriptions from Discord.
- `/confess <message>` — anonymous confessions with cooldown and configurable color.
- Achievement rarity badges ("First of the day", rare advancement threshold).
- Player activity storage (last_seen, first_join, sessions, advancement unlocks, follows).
- `ColorUtil.toDiscordMarkdown()` for `&l`, `&o`, `&n`, `&m` conversion.
- `FollowModule` — in-memory cache with non-blocking DM dispatch.
- `PlayerProfileBuilder` for profile card embeds with Discord username resolution.
- In-game `/confess <message>` command for anonymous confessions.

### Changed
- `config-version` bumped to 4. Default avatar changed to mc-heads.net.
- `HeadUtil` rewritten for mc-heads.net with `avatar()`, `body()`, `combo()`.
- Storage backends gained 12 new methods for activity, advancements, and follows.
- `AdvancementListener` persists unlocks, reads rarity stats async, guards against duplicates.
- `UpdateChecker` interval 6h → 5h. Silent Discord notice fires once per release.
- `JoinQuitListener` writes last_seen and increments sessions on every join/quit.
- First-join detection uses storage instead of `player.hasPlayedBefore()`.

### Fixed
- `SetupCommand` "Loading options failed" bug and NPE on removed ticket categories.
- `JoinQuitListener` null-safe bot connection checks.
- `/seen` avatar resolution and "never joined" message.
- `FollowModule.onPlayerJoin` no longer blocks scheduler thread.
- `MySQLStorage.isFollowing` uses `SELECT COUNT(*)` instead of fetching all followers.
- Profile card shows actual Discord username instead of raw ID.
- Confession handles use monotonic counter instead of `hash % 10000`.
- Confession embeds use a real love-letter emoji instead of a Discord shortcode.
- Stat update events match the calling thread, fixing Paper quit-event crashes.
- JDA SLF4J provider packaging fixed so startup does not use the fallback logger.
- Ticket setup now uses the guided `/setup` wizard only and posts a ticket-specific setup flow.
- Ticket creation ignores placeholder support-role IDs instead of aborting channel creation.
- Setup and follow buttons use real emoji instead of Discord shortcode text.
- Ticket panel dropdown values now submit category IDs instead of display labels.
- `/panel` no longer crashes in thread or forum channels.
- `UpdateChecker` Discord announcement retries on failure.

## [1.1.0] - 2026-06-06

### Changed
- Version bumped to 1.1.0. `api-version` set to `1.20`.
- `config.yml` and `messages.yml` rewritten without marketing language.
- Status embed centralised in `StatusEmbedBuilder`.
- Avatar URLs centralised in `HeadUtil`, message templates in `PlaceholderUtil`.
- Ticket panel redesigned: `StringSelectMenu` dropdown + "Quick Open" button.
- Status embed: memory progress bar, color-coded health indicator, guild icon thumbnail.
- Performance embed: Unicode sparklines, per-row TPS/Memory fields, alert fields.
- Join/quit embeds rebuilt with title, thumbnail, fields, and footer.
- `StatusModule` and `PerformanceModule` persist message IDs to dedicated YAML files.
- `ConfigManager` exposes `getConfig()` for tests.
- JUnit 5 test suite: config, tickets, status, update-checker, heads, YAML storage.
- Configurable ticket categories (`tickets.categories` list).
- `/panel` slash command and `/zdiscord panel` in-game command.
- `/zdiscord update [check|dismiss]` with clickable notification and dismiss shortcut.
- UpdateChecker re-runs every 5 hours.
- Chat bridge listens for Paper's `AsyncChatEvent` and legacy `AsyncPlayerChatEvent`.

### Fixed
- `ConfigManager` no longer overwrites user config on version bump.
- `ConsoleModule` hooks only the server root logger (fixes double-logging).
- `WebhookManager` replaces forbidden words with `Player` (Discord rejects asterisks).
- `BotManager.connect()` no longer requests non-existent `CacheFlag.MEMBER_OVERRIDES`.
- `StaffChatModule` uses `ConcurrentHashMap.newKeySet()`.
- `TPSUtil` uses `volatile` lazy-init flag.
- `ZDiscordCommand.handleDump` uses try-with-resources.
- `JoinQuitListener` no longer reports -1 player count on quit.
- `DiscordChatListener` requires `misc.console-role` and rejects dangerous commands.
- `WebhookManager` retries on webhook creation failure.
- Ticket creator count decrements on Discord-initiated close.
- `PlaceholderUtil` strips both `&` and `\u00A7` colour codes.
- `ColorUtil` handles null/empty/malformed hex.
- `HeadUtil` handles null names without NPE.

### Added
- Apache 2.0 license headers on all Java source files.
- `ReconnectListener`, `TicketButtonListener`, `SetupCommand`, `SlashCommandManager` wired as JDA listeners.
- `/setup` slash command with interactive module/channel/role wizard.
- Discord role grant on link (`linking.linked-role`).
- Link reward commands via `PlaceholderUtil`.
- `UpdateChecker` connect/read timeouts and explicit UTF-8 charset.
- MySQL leak detection and validation timeout.
- `ReactionRoleModule` grants LuckPerms permissions via `lp user <uuid> permission set <node>`.
- `/zdiscord dump` writes diagnostics file with version, platform, and module state.

### Removed
- Pre-built `ZDiscord-1.0.0-beta.jar` from the repo.
- `.github/workflows/deployer-pipeline.yml` (allowed anyone pushing `workspace.zip` to overwrite the repo).
- Fake SpotBugs / quality / benchmark steps from build workflow.
- ASCII-art banner in `ZDiscord.onEnable`.
- "Premium" marketing language from `plugin.yml`.

## [1.0.0] - Initial release

Initial public release.
