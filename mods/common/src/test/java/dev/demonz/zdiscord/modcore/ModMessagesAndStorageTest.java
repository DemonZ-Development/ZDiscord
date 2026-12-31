package dev.demonz.zdiscord.modcore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModMessagesAndStorageTest {

    private static final Logger LOG = Logger.getLogger("ModMessagesAndStorageTest");
    private static final UUID PLAYER = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    @Test
    void usesNamespacedDefaultMessagesResource() {
        assertNull(ModMessages.class.getResource("/messages.yml"));
        assertNotNull(ModMessages.class.getResource(ModMessages.DEFAULT_MESSAGES_RESOURCE));
    }

    @Test
    void bundledMessagesLoadWithPrefixAndLegacyTranslation(@TempDir Path tmp) {
        ModMessages messages = new ModMessages(tmp, LOG);
        String reloaded = messages.get("reload-success");
        assertTrue(reloaded.contains("Configuration reloaded."), reloaded);
        assertEquals("§aHello §cWorld", ModMessages.translateLegacy("&aHello &cWorld"));
        assertEquals("Hello World", ModMessages.stripLegacy("§aHello §cWorld"));
        assertEquals("§x§f§f§0§0§0§0Red", ModMessages.translateLegacy("&#FF0000Red"));
    }

    @Test
    void storageRoundTripsLinksDataActivityAdvancementsAndFollows(@TempDir Path tmp) {
        ModStorage storage = new ModStorage(tmp, LOG);
        storage.init();

        storage.saveLink(PLAYER, "1450764101121999019");
        assertEquals("1450764101121999019", storage.loadLinks().get(PLAYER));

        storage.setData("festivals.wish.christmas", "2026-12-25");
        assertEquals("2026-12-25", storage.getData("festivals.wish.christmas", ""));

        storage.setFirstJoin(PLAYER, 1000L);
        storage.setFirstJoin(PLAYER, 2000L);
        assertEquals(1000L, storage.getFirstJoin(PLAYER));
        storage.setLastSeen(PLAYER, 5000L);
        assertEquals(5000L, storage.getLastSeen(PLAYER));
        storage.incrementSessions(PLAYER);
        storage.incrementSessions(PLAYER);
        assertEquals(2L, storage.getSessions(PLAYER));

        assertTrue(storage.recordAdvancementUnlockIfNew(PLAYER, "minecraft:story/root"));
        assertFalse(storage.recordAdvancementUnlockIfNew(PLAYER, "minecraft:story/root"));
        assertEquals(1, storage.getPlayerAdvancementCount(PLAYER));
        assertEquals(1, storage.getAdvancementUnlockerCount("minecraft:story/root"));
        assertEquals(1, storage.getAdvancementActivePlayerCount());

        storage.addFollower(PLAYER, "1450764101121999019");
        assertTrue(storage.isFollowing(PLAYER, "1450764101121999019"));
        assertTrue(storage.getFollowedPlayers("1450764101121999019").contains(PLAYER));

        storage.removeLink(PLAYER);
        assertFalse(storage.loadLinks().containsKey(PLAYER));
    }

    @Test
    void accountLinksCodeRedeemUnlinkAndExpiry(@TempDir Path tmp) {
        ModStorage storage = new ModStorage(tmp, LOG);
        storage.init();
        long[] now = {1_000_000L};
        ModAccountLinks links = new ModAccountLinks(storage, () -> now[0]);

        String code = links.code(PLAYER, false);
        assertTrue(code != null && !code.isBlank());
        var change = links.redeem("1450764101121999019", code);
        assertEquals(PLAYER, change.player());
        assertEquals("1450764101121999019", links.discord(PLAYER));
        assertEquals(PLAYER, links.player("1450764101121999019"));

        assertEquals("1450764101121999019", links.unlink(PLAYER));
        assertEquals(null, links.discord(PLAYER));

        String expiring = links.code(PLAYER, false);
        now[0] += 6 * 60 * 1000L;
        assertEquals(null, links.redeem("1450764101121999019", expiring));
    }
}
