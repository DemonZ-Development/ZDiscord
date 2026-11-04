package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModLoaderRuntimeTest {

    @Test
    void formatCombinesVersionAndModCount() {
        assertEquals("unknown", ModLoaderRuntime.format(null, 0));
        assertEquals("unknown", ModLoaderRuntime.format(" ", 0));
        assertEquals("1 mod", ModLoaderRuntime.format(null, 1));
        assertEquals("3 mods", ModLoaderRuntime.format("", 3));
        assertEquals("0.18.0", ModLoaderRuntime.format("0.18.0", 0));
        assertEquals("0.18.0 (42 mods)", ModLoaderRuntime.format("0.18.0", 42));
        assertEquals("0.18.0 (1 mod)", ModLoaderRuntime.format("0.18.0", 1));
    }

    @Test
    void summaryAndLookupUseRuntimeDetails() {
        ModLoaderRuntime runtime = new ModLoaderRuntime(
                Map.of("Fabric", "0.18.0 (42 mods)"), Set.of("FabricAPI", "Sodium"));
        assertTrue(runtime.hasDetails());
        assertEquals("Fabric 0.18.0 (42 mods)", runtime.summary());
        assertEquals("0.18.0 (42 mods)", runtime.loaderVersion("Fabric"));
        assertTrue(runtime.isModLoaded("sodium"));
        assertTrue(runtime.isModLoaded("FABRICAPI"));
        assertFalse(runtime.isModLoaded("missing"));
        assertEquals(Set.of("fabricapi", "sodium"), runtime.loadedMods());
    }

    @Test
    void emptyRuntimeHasNoDetails() {
        ModLoaderRuntime runtime = ModLoaderRuntime.empty();
        assertFalse(runtime.hasDetails());
        assertEquals("none", runtime.summary());
        assertTrue(runtime.loadedMods().isEmpty());
    }

    @Test
    void detectWithoutLoaderClassesReportsUnknownVersions() {
        ModLoaderRuntime runtime = ModLoaderRuntime.detect(
                new LinkedHashSet<>(java.util.List.of("Fabric", "NeoForge")), name -> false);
        assertEquals("unknown", runtime.details().get("Fabric"));
        assertEquals("unknown", runtime.details().get("NeoForge"));
        assertEquals("Fabric, NeoForge", runtime.summary());
    }

    @Test
    void detectWithNoLoadersIsEmpty() {
        assertFalse(ModLoaderRuntime.detect(Set.of(), name -> true).hasDetails());
        assertFalse(ModLoaderRuntime.detect(null, name -> true).hasDetails());
    }
}
