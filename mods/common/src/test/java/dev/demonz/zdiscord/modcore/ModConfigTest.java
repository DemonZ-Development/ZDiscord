package dev.demonz.zdiscord.modcore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModConfigTest {

    private static final Logger LOG = Logger.getLogger("ModConfigTest");

    @Test
    void usesNamespacedDefaultConfigResource() {
        assertNull(ModConfig.class.getResource("/config.yml"));
        assertNotNull(ModConfig.class.getResource(ModConfig.DEFAULT_CONFIG_RESOURCE));
    }

    @Test
    void createsDefaultConfigAtCurrentVersion(@TempDir Path tmp) {
        ModConfig config = new ModConfig(tmp, LOG);
        assertEquals(18, config.version());
        assertEquals(ModConfig.CURRENT_VERSION, config.version());
        assertTrue(Files.exists(tmp.resolve("zdiscord").resolve("config.yml")));
        assertEquals("YOUR_BOT_TOKEN_HERE", config.getString("bot.token"));
        assertEquals("YOUR_GUILD_ID_HERE", config.getString("bot.guild-id"));
        assertEquals("YOUR_CHAT_CHANNEL_ID", config.getString("channels.chat"));
        assertEquals(30, config.getInt("festivals.countdown-days", 0));
        assertTrue(config.getBoolean("role-sync.enabled", false));
        assertTrue(config.getBoolean("festivals.enabled", false));
    }

    @Test
    void recoversFromForeignFloodgateConfig(@TempDir Path tmp) throws Exception {
        Path dir = tmp.resolve("zdiscord");
        Files.createDirectories(dir);
        String foreign = """
                key-file-name: key.pem
                username-prefix: .
                replace-spaces: true
                disconnect:
                  invalid-key: Please connect through the official Geyser
                  invalid-arguments-length: Expected {} arguments, got {}. Is Geyser up-to-date?
                player-link:
                  enabled: true
                  require-link: false
                  enable-own-linking: false
                  allowed: true
                  link-code-timeout: 300
                  type: sqlite
                  enable-global-linking: true
                metrics:
                  enabled: true
                  uuid: ${metrics.uuid}
                config-version: 18
                """;
        Files.writeString(dir.resolve("config.yml"), foreign);

        ModConfig config = new ModConfig(tmp, LOG);

        assertEquals("YOUR_BOT_TOKEN_HERE", config.getString("bot.token"));
        assertEquals("YOUR_GUILD_ID_HERE", config.getString("bot.guild-id"));
        assertEquals("YOUR_CHAT_CHANNEL_ID", config.getString("channels.chat"));
        assertFalse(config.contains("key-file-name"));
        assertFalse(config.contains("player-link"));
        assertTrue(Files.exists(dir.resolve("config.yml.bak")));
        assertEquals(foreign, Files.readString(dir.resolve("config.yml.bak")));
    }

    @Test
    void migrationPreservesExistingValues(@TempDir Path tmp) throws Exception {
        Path dir = tmp.resolve("zdiscord");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("config.yml"), """
                config-version: 17
                bot:
                  token: keep-this-token
                festivals:
                  countdown-days: 7
                """);

        ModConfig config = new ModConfig(tmp, LOG);

        assertEquals("keep-this-token", config.getString("bot.token"));
        assertEquals(7, config.getInt("festivals.countdown-days", 30));
        assertTrue(config.getBoolean("festivals.enabled", false));
        assertTrue(config.getBoolean("role-sync.enabled", false));
        assertEquals(18, config.version());
    }

    @Test
    void typedGettersParseValues(@TempDir Path tmp) throws Exception {
        Path dir = tmp.resolve("zdiscord");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("config.yml"), """
                config-version: 18
                sample:
                  name: test
                  flag: true
                  count: 42
                  ratio: 0.25
                  items: [a, b]
                """);

        ModConfig config = new ModConfig(tmp, LOG);

        assertEquals("test", config.getString("sample.name"));
        assertTrue(config.getBoolean("sample.flag", false));
        assertEquals(42, config.getInt("sample.count", 0));
        assertEquals(0.25, config.getDouble("sample.ratio", 0.0));
        assertEquals(java.util.List.of("a", "b"), config.getStringList("sample.items"));
    }
}
