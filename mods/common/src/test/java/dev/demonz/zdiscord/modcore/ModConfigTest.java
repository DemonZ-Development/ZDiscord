package dev.demonz.zdiscord.modcore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModConfigTest {

    private static final Logger LOG = Logger.getLogger("ModConfigTest");

    @Test
    void createsDefaultConfigAtCurrentVersion(@TempDir Path tmp) {
        ModConfig config = new ModConfig(tmp, LOG);
        assertEquals(18, config.version());
        assertEquals(ModConfig.CURRENT_VERSION, config.version());
        assertTrue(Files.exists(tmp.resolve("zdiscord").resolve("config.yml")));
        assertEquals(30, config.getInt("festivals.countdown-days", 0));
        assertTrue(config.getBoolean("role-sync.enabled", false));
        assertTrue(config.getBoolean("festivals.enabled", false));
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
