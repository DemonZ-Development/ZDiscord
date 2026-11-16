package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StartupBannerTest {

    @Test
    void moduleCountIncludesRecentlyAddedModules() {
        Object[] modules = new Object[20];
        modules[1] = new Object();
        modules[14] = new Object();
        modules[15] = new Object();
        modules[16] = new Object();
        modules[17] = new Object();
        modules[18] = new Object();
        modules[19] = new Object();

        assertEquals(new StartupBanner.ModuleCount(7, 20), StartupBanner.countModules(modules));
    }
}
