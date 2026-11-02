package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SoundUtilTest {

    @Test
    void normalizesConfiguredSoundNames() {
        assertEquals("block_snow_place", SoundUtil.normalize("BLOCK_SNOW_PLACE"));
        assertEquals("block_snow_place", SoundUtil.normalize("block.snow.place"));
        assertEquals("block_snow_place", SoundUtil.normalize("minecraft:block.snow.place"));
        assertEquals("ambient_cave", SoundUtil.normalize("  Ambient_Cave  "));
        assertEquals("", SoundUtil.normalize(null));
    }

    @Test
    void returnsFallbackForBlankOrUnknownSounds() {
        assertNull(SoundUtil.resolve("", null));
        assertNull(SoundUtil.resolve(null, null));
        assertNull(SoundUtil.resolve("not_a_real_sound", null));
    }
}
