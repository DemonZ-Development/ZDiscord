package dev.demonz.zdiscord.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateCheckerTest {

    @Test
    void overflowingVersionNumbersReturnFalse() {
        assertFalse(UpdateChecker.isNewer("999999999999999.0.0", "1.0.0"));
        assertFalse(UpdateChecker.isNewer("1.0.0", "999999999999999.0.0"));
    }

    @Test
    void equalVersionsAreNotNewer() {
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"));
        assertFalse(UpdateChecker.isNewer("1.2.3", "1.2.3"));
    }

    @Test
    void higherMajorIsNewer() {
        assertTrue(UpdateChecker.isNewer("2.0.0", "1.99.99"));
    }

    @Test
    void higherMinorIsNewer() {
        assertTrue(UpdateChecker.isNewer("1.3.0", "1.2.9"));
    }

    @Test
    void higherPatchIsNewer() {
        assertTrue(UpdateChecker.isNewer("1.2.4", "1.2.3"));
    }

    @Test
    void lowerVersionsAreNotNewer() {
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.1"));
        assertFalse(UpdateChecker.isNewer("0.9.0", "1.0.0"));
    }

    @Test
    void releaseIsNewerThanPrerelease() {
        assertTrue(UpdateChecker.isNewer("1.2.3", "1.2.3-beta"));
        assertTrue(UpdateChecker.isNewer("1.2.3", "1.2.3-beta.1"));
    }

    @Test
    void prereleaseIsNotNewerThanRelease() {
        assertFalse(UpdateChecker.isNewer("1.2.3-beta", "1.2.3"));
    }

    @Test
    void handlesTwoSegmentVersions() {
        assertTrue(UpdateChecker.isNewer("1.3", "1.2"));
        assertFalse(UpdateChecker.isNewer("1.2", "1.2"));
    }

    @Test
    void unparseableStringsReturnFalse() {
        assertFalse(UpdateChecker.isNewer("not-a-version", "1.0.0"));
        assertFalse(UpdateChecker.isNewer("1.0.0", "garbage"));
    }

    @Test
    void nullsReturnFalse() {
        assertFalse(UpdateChecker.isNewer(null, "1.0.0"));
        assertFalse(UpdateChecker.isNewer("1.0.0", null));
    }

    @Test
    void parsesDemonzUpdatePayload() {
        assertEquals("1.6.0", UpdateChecker.parseDemonzLatest(
                "{\"latest_version\":\"1.6.0\",\"project\":{\"slug\":\"zdiscord\"}}"));
        assertTrue(UpdateChecker.parseDemonzLatest("{\"latest_version\":null}") == null);
        assertTrue(UpdateChecker.parseDemonzLatest("not json") == null);
        assertTrue(UpdateChecker.parseDemonzLatest("") == null);
    }

    @Test
    void parsesModrinthVersionArray() {
        assertEquals("1.6.0", UpdateChecker.parseModrinthLatest(
                "[{\"version_number\":\"1.6.0\",\"name\":\"ZDiscord 1.6.0\"}]"));
        assertTrue(UpdateChecker.parseModrinthLatest("[]") == null);
        assertTrue(UpdateChecker.parseModrinthLatest("[{\"name\":\"missing\"}]") == null);
        assertTrue(UpdateChecker.parseModrinthLatest("not json") == null);
    }

    @Test
    void newestCombinesDemonzAndModrinthResults() {
        assertEquals("1.6.0", UpdateChecker.newest("1.6.0", "1.5.0"));
        assertEquals("1.6.0", UpdateChecker.newest("1.5.0", "1.6.0"));
        assertEquals("1.5.1", UpdateChecker.newest("1.5.1", null));
        assertEquals("1.5.1", UpdateChecker.newest(null, "1.5.1"));
        assertEquals("1.5.1", UpdateChecker.newest("1.5.1", "1.5.1"));
        assertTrue(UpdateChecker.newest(null, null) == null);
    }

    @Test
    void buildsPlatformAndVersionScopedUpdateUrls() {
        String dzd = UpdateChecker.demonzUrl("1.6.0", "Paper", "26.4");
        assertTrue(dzd.contains("current_version=1.6.0"));
        assertTrue(dzd.contains("platform=paper"));
        assertTrue(dzd.contains("mc=26.4"));
        assertTrue(dzd.contains("channel=release"));
        String mr = UpdateChecker.modrinthUrl("Folia", "26.4");
        assertTrue(mr.contains("loaders="));
        assertTrue(mr.contains("folia"));
        assertTrue(mr.contains("game_versions="));
        assertTrue(mr.contains("26.4"));
    }
}
