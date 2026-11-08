package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckPermsBridgeTest {

    private static final UUID PLAYER = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    @Test
    void acceptsSafeGroupNames() {
        assertTrue(LuckPermsBridge.validGroup("vip"));
        assertTrue(LuckPermsBridge.validGroup("group.vip_2"));
        assertTrue(LuckPermsBridge.validGroup("staff-team"));
        assertFalse(LuckPermsBridge.validGroup(""));
        assertFalse(LuckPermsBridge.validGroup("   "));
        assertFalse(LuckPermsBridge.validGroup(null));
        assertFalse(LuckPermsBridge.validGroup("vip; op"));
        assertFalse(LuckPermsBridge.validGroup("vip group"));
        assertFalse(LuckPermsBridge.validGroup("vip$here"));
    }

    @Test
    void buildsGroupCommands() {
        assertEquals("lp user " + PLAYER + " parent add vip",
                LuckPermsBridge.groupCommand(PLAYER, "vip", true));
        assertEquals("lp user " + PLAYER + " parent remove vip",
                LuckPermsBridge.groupCommand(PLAYER, " vip ", false));
        assertNull(LuckPermsBridge.groupCommand(PLAYER, "vip; say hacked", true));
        assertNull(LuckPermsBridge.groupCommand(null, "vip", true));
    }
}
