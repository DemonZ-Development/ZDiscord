package dev.demonz.zdiscord.modcore;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModUpdateCheckerAndRoleSyncTest {

    private static final String ROLE = "1450764101121999019";

    @Test
    void parsesBothUpdateSources() {
        assertEquals("1.7.0", ModUpdateChecker.parseDemonzLatest(
                "{\"latest_version\":\"1.7.0\"}"));
        assertEquals("1.7.0", ModUpdateChecker.parseModrinthLatest(
                "[{\"version_number\":\"1.7.0\"}]"));
        assertEquals(null, ModUpdateChecker.parseDemonzLatest("not json"));
        assertEquals(null, ModUpdateChecker.parseModrinthLatest("[]"));
    }

    @Test
    void versionComparisonAndNewestSelection() {
        assertTrue(ModUpdateChecker.isNewer("1.7.0", "1.6.0"));
        assertFalse(ModUpdateChecker.isNewer("1.6.0", "1.6.0"));
        assertTrue(ModUpdateChecker.isNewer("1.6.0", "1.6.0-beta"));
        assertEquals("1.7.0", ModUpdateChecker.newest("1.6.0", "1.7.0"));
        assertEquals("1.6.0", ModUpdateChecker.newest(null, "1.6.0"));
    }

    @Test
    void roleSyncMappingsParseAndRejectInvalidEntries() {
        List<String> warnings = new ArrayList<>();
        var mappings = RoleSyncService.parseMappings(List.of(
                Map.of("discord-role-id", ROLE, "luckperms-group", "vip"),
                Map.of("role-id", ROLE, "group", "staff", "direction", "both"),
                Map.of("discord-role-id", "bad", "luckperms-group", "vip"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "bad;group")), warnings::add);

        assertEquals(2, mappings.size());
        assertEquals(RoleSyncService.Direction.DISCORD_TO_MINECRAFT, mappings.get(0).direction());
        assertEquals(RoleSyncService.Direction.BOTH, mappings.get(1).direction());
        assertEquals(2, warnings.size());
    }

    @Test
    void buildsScopedUpdateUrlsForModLoaders() {
        String dzd = ModUpdateChecker.demonzUrl("1.6.0", "Fabric", "26.4");
        assertTrue(dzd.contains("current_version=1.6.0"));
        assertTrue(dzd.contains("platform=fabric"));
        assertTrue(dzd.contains("mc=26.4"));
        assertTrue(dzd.contains("channel=release"));
        String mr = ModUpdateChecker.modrinthUrl("NeoForge", "26.4.1");
        assertTrue(mr.contains("neoforge"));
        assertTrue(mr.contains("26.4.1"));
        String forgeDzd = ModUpdateChecker.demonzUrl("1.6.0", "Forge", "26.4.1");
        assertTrue(forgeDzd.contains("platform=forge"));
        assertTrue(forgeDzd.contains("mc=26.4.1"));
        String forgeMr = ModUpdateChecker.modrinthUrl("Forge", "26.4.1");
        assertTrue(forgeMr.contains("forge"));
        assertTrue(forgeMr.contains("26.4.1"));
    }

    @Test
    void helperSanitizationAndSecurityGuardsWork() {
        assertEquals("Player123", ModWebhookManager.sanitizeUsername("Discord123"));
        assertEquals("Player", ModWebhookManager.sanitizeUsername("clyde"));
        assertTrue(ModConsoleService.isPermanentlyDenied("op"));
        assertTrue(ModConsoleService.isPermanentlyDenied("stop"));
        assertFalse(ModConsoleService.isPermanentlyDenied("list"));
        assertEquals(0x2ECC71, ModColorUtil.parseHexInt("#2ECC71", 0));
        assertEquals("1h 1m", ModColorUtil.formatDuration(3660));
        assertEquals("", ModPerformanceService.sparkline(new double[0], 20.0));
        assertEquals(3, ModPerformanceService.sparkline(new double[]{0, 10, 20}, 20.0).length());
    }

    @Test
    void seasonalMessageKeysExistInBundledMessages(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        ModMessages messages = new ModMessages(dir, java.util.logging.Logger.getAnonymousLogger());
        List<String> suffixes = List.of(
                "-in-game-open", "-in-game-greeting", "-in-game-finale", "-in-game-countdown",
                "-in-game-milestone", "-disabled", "-state-active", "-state-upcoming",
                "-status", "-score", "-top-header", "-top-entry", "-empty",
                "-join-title", "-join-subtitle", "-discord-footer", "-discord-active",
                "-discord-upcoming", "-discord-empty", "-discord-ranking", "-discord-open-title",
                "-discord-open", "-discord-finale-title", "-discord-finale",
                "-discord-countdown-title", "-discord-countdown", "-discord-milestone-title",
                "-discord-milestone");
        for (String section : List.of("halloween", "winter")) {
            for (String suffix : suffixes) {
                String value = messages.getRaw(section + suffix);
                assertFalse(value.equals(section + suffix), "Missing key: " + section + suffix);
                assertFalse(value.startsWith("Missing message:"), "Missing key: " + section + suffix);
            }
        }
    }
}
