# Accessibility Statement

ZDiscord keeps Minecraft and Discord integration readable through plain text, standard UI components, and server-side configuration. Players do not need custom client mods or resource packs to use any feature.

## Commitment

DemonZ Development keeps ZDiscord usable with keyboard navigation, screen readers, scaled text, and high-contrast themes across Minecraft and Discord. When users report barriers in output, formatting, documentation, or configuration, we prioritize fixes that stay compatible with stock clients.

## Supported environments

- **Minecraft servers**: Paper, Folia, Spigot, Purpur, Fabric, NeoForge, and Forge running Minecraft Java Edition 26.1 through 26.4.1 on Java 25+. All bridge features run server-side, so players keep standard Minecraft client options including Narrator, chat scale, text background opacity, and high contrast.
- **Discord clients**: Desktop, web, and mobile Discord apps. Slash commands, buttons, select menus, status panels, and chat relays use standard Discord components that work with Discord keyboard shortcuts, themes, zoom, and screen-reader labels.
- **Configuration and logs**: `config.yml` and `messages.yml` (under `plugins/ZDiscord/` or `config/zdiscord/`) use plain YAML editable in any text editor. Ticket transcripts export as split Markdown files readable without proprietary viewers.

## Known limitations

- **Avatar and embed rendering**: Webhook avatars and status thumbnails (`mc-heads.net` or SkinsRestorer) rely on Discord client rendering and do not expose custom alt text in every view.
- **Color contrast and formatting**: Default chat prefixes and embed colors may not suit every contrast preference. Administrators can adjust text, prefixes, and color codes in `messages.yml`.
- **Console streaming**: Forwarded server logs mirror raw output from the host server software, including ANSI sequences where present.
- **Seasonal events**: Optional Halloween (`10-31`) and Winter (`12-15` to `01-05`) modules use particles and sound cues during hunts. You can disable either module in `config.yml`.
- **Project media**: Animated banner and logo files (`assets/banner-card.webp`, `assets/logo.webp`) rely on browser and platform rendering. `README.md` provides descriptive alt text.

## Reporting accessibility barriers

If you encounter a barrier while configuring or using ZDiscord, contact us through any channel below:

- **Email**: [demonzdevelopment@gmail.com](mailto:demonzdevelopment@gmail.com)
- **GitHub Issues**: [Open an issue](https://github.com/DemonZ-Development/ZDiscord/issues)
- **Discord**: [Join the support server](https://discord.com/invite/GYsTt96ypf)

Include the ZDiscord version, server software (Paper, Folia, Spigot, Fabric, NeoForge, or Forge), Minecraft or Discord client platform, assistive technology if applicable, and steps to reproduce the barrier. We aim to acknowledge reports within one week.
