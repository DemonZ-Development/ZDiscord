package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPlatformTest {

    private static final String PAPER_CHAT = "io.papermc.paper.event.player.AsyncChatEvent";
    private static final String FOLIA_REGION = "io.papermc.paper.threadedregions.RegionizedServer";
    private static final String FABRIC_LOADER = "net.fabricmc.loader.api.FabricLoader";
    private static final String QUILT_LOADER = "org.quiltmc.loader.api.QuiltLoader";
    private static final String NEOFORGE_LOADER = "net.neoforged.fml.ModList";
    private static final String FORGE_LOADER = "net.minecraftforge.fml.ModList";

    @Test
    void detectsPaper26xWithJava25() {
        ServerPlatform platform = ServerPlatform.detect("Paper", "26.4-R0.1-SNAPSHOT", "26.4",
                "25.0.1", name -> name.equals(PAPER_CHAT));

        assertEquals("Paper", platform.software());
        assertEquals("26.4", platform.minecraftVersion());
        assertEquals("26.4-R0.1-SNAPSHOT", platform.bukkitVersion());
        assertEquals(25, platform.javaMajor());
        assertTrue(platform.modLoaders().isEmpty());
        assertFalse(platform.hybrid());
        assertTrue(platform.minecraftSupported());
        assertTrue(platform.javaSupported());
    }

    @Test
    void detectsFolia() {
        ServerPlatform platform = ServerPlatform.detect("Folia", "26.2-R0.1-SNAPSHOT", "26.2",
                "25", name -> name.equals(FOLIA_REGION) || name.equals(PAPER_CHAT));

        assertEquals("Folia", platform.software());
        assertTrue(platform.minecraftSupported());
    }

    @Test
    void detectsYouerAsNeoForgeHybrid() {
        ServerPlatform platform = ServerPlatform.detect("Youer", "26.3-R0.1-SNAPSHOT", "26.3",
                "25", name -> false);

        assertEquals("Youer", platform.software());
        assertTrue(platform.hybrid());
        assertEquals(Set.of("NeoForge"), platform.modLoaders());
        assertTrue(platform.minecraftSupported());
    }

    @Test
    void detectsCardboardAsFabricHybrid() {
        ServerPlatform platform = ServerPlatform.detect("Cardboard", "26.1-R0.1-SNAPSHOT", "26.1",
                "25", name -> false);

        assertEquals("Cardboard", platform.software());
        assertTrue(platform.hybrid());
        assertEquals(Set.of("Fabric"), platform.modLoaders());
    }

    @Test
    void detectsFabricClassAlongsidePaper() {
        ServerPlatform platform = ServerPlatform.detect("Paper", "26.4-R0.1-SNAPSHOT", "26.4",
                "25", name -> name.equals(PAPER_CHAT) || name.equals(FABRIC_LOADER));

        assertEquals("Paper", platform.software());
        assertTrue(platform.hybrid());
        assertTrue(platform.modLoaders().contains("Fabric"));
    }

    @Test
    void detectsQuiltNeoForgeAndForgeLoaders() {
        ServerPlatform quilt = ServerPlatform.detect("Paper", "26.1-R0.1-SNAPSHOT", "26.1",
                "25", name -> name.equals(QUILT_LOADER));
        ServerPlatform neo = ServerPlatform.detect("Paper", "26.1-R0.1-SNAPSHOT", "26.1",
                "25", name -> name.equals(NEOFORGE_LOADER));
        ServerPlatform forge = ServerPlatform.detect("Paper", "26.1-R0.1-SNAPSHOT", "26.1",
                "25", name -> name.equals(FORGE_LOADER));

        assertTrue(quilt.modLoaders().contains("Quilt"));
        assertTrue(neo.modLoaders().contains("NeoForge"));
        assertTrue(forge.modLoaders().contains("Forge"));
        assertTrue(quilt.hybrid());
        assertTrue(neo.hybrid());
        assertTrue(forge.hybrid());
    }

    @Test
    void supportsOnlyJavaEdition26xRange() {
        assertTrue(ServerPlatform.isSupportedMinecraft("26.1"));
        assertTrue(ServerPlatform.isSupportedMinecraft("26.4"));
        assertTrue(ServerPlatform.isSupportedMinecraft("26.4.1"));
        assertTrue(ServerPlatform.isSupportedMinecraft("26.4-R0.1-SNAPSHOT"));
        assertTrue(ServerPlatform.isSupportedMinecraft("26.4.1-R0.1-SNAPSHOT"));
        assertFalse(ServerPlatform.isSupportedMinecraft("26.0"));
        assertFalse(ServerPlatform.isSupportedMinecraft("26.5"));
        assertFalse(ServerPlatform.isSupportedMinecraft("1.21.4"));
        assertFalse(ServerPlatform.isSupportedMinecraft("unknown"));
    }

    @Test
    void derivesMinecraftVersionFromBukkitVersion() {
        ServerPlatform platform = ServerPlatform.detect("Spigot", "26.4-R0.1-SNAPSHOT", "",
                "25", name -> false);

        assertEquals("26.4", platform.minecraftVersion());
        assertTrue(platform.minecraftSupported());
    }

    @Test
    void parsesJavaMajorVersions() {
        assertEquals(25, ServerPlatform.parseJavaMajor("25.0.1"));
        assertEquals(25, ServerPlatform.parseJavaMajor("25"));
        assertEquals(21, ServerPlatform.parseJavaMajor("21.0.4"));
        assertEquals(8, ServerPlatform.parseJavaMajor("1.8.0_402"));
        assertEquals(0, ServerPlatform.parseJavaMajor(""));
        assertEquals(0, ServerPlatform.parseJavaMajor(null));
    }

    @Test
    void runtimeDetailsFlowIntoPlatformAndSummary() {
        ServerPlatform platform = new ServerPlatform("Paper", "26.4", "26.4-R0.1-SNAPSHOT", 25,
                java.util.Set.of("Fabric"), true,
                new ModLoaderRuntime(java.util.Map.of("Fabric", "0.18.0 (42 mods)"),
                        java.util.Set.of("fabric-api", "sodium")));

        assertEquals("0.18.0 (42 mods)", platform.loaderVersion("Fabric"));
        assertEquals(java.util.Map.of("Fabric", "0.18.0 (42 mods)"), platform.loaderVersions());
        assertTrue(platform.loadedMods().contains("sodium"));
        assertTrue(platform.isModLoaded("Sodium"));
        assertFalse(platform.isModLoaded("missing"));
        assertEquals("Fabric 0.18.0 (42 mods)", platform.loaderSummary());
    }

    @Test
    void detectedLoaderWithoutRuntimeProbeReportsUnknown() {
        ServerPlatform platform = ServerPlatform.detect("Paper", "26.4-R0.1-SNAPSHOT", "26.4",
                "25", name -> name.equals(PAPER_CHAT) || name.equals(FABRIC_LOADER));

        assertEquals("unknown", platform.loaderVersion("Fabric"));
        assertEquals("Fabric", platform.loaderSummary());
        assertTrue(platform.loadedMods().isEmpty());
    }

    @Test
    void flagsUnsupportedJavaAndMinecraft() {
        ServerPlatform platform = ServerPlatform.detect("Paper", "1.20.4-R0.1-SNAPSHOT", "1.20.4",
                "17", name -> name.equals(PAPER_CHAT));

        assertFalse(platform.javaSupported());
        assertFalse(platform.minecraftSupported());
        assertEquals("none", platform.loaderSummary());
    }
}
