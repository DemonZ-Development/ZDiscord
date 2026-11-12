package dev.demonz.zdiscord.modules;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoleSyncModuleTest {

    private static final String ROLE = "1450764101121999019";
    private static final String OTHER_ROLE = "1557496612056735844";

    @Test
    void parsesBothKeySpellingsAndDirections() {
        List<String> warnings = new ArrayList<>();
        var mappings = RoleSyncModule.parseMappings(List.of(
                Map.of("discord-role-id", ROLE, "luckperms-group", "vip"),
                Map.of("role-id", OTHER_ROLE, "group", "staff", "direction", "both"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "donator",
                        "direction", "minecraft-to-discord")), warnings::add);

        assertEquals(3, mappings.size());
        assertEquals(RoleSyncModule.Direction.DISCORD_TO_MINECRAFT, mappings.get(0).direction());
        assertEquals("vip", mappings.get(0).luckyPermsGroup());
        assertEquals(RoleSyncModule.Direction.BOTH, mappings.get(1).direction());
        assertEquals(RoleSyncModule.Direction.MINECRAFT_TO_DISCORD, mappings.get(2).direction());
        assertEquals(0, warnings.size());
    }

    @Test
    void skipsInvalidIdsGroupsDirectionsAndDuplicates() {
        List<String> warnings = new ArrayList<>();
        var mappings = RoleSyncModule.parseMappings(List.of(
                Map.of("discord-role-id", "not-a-role", "luckperms-group", "vip"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "vip; op"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "vip", "direction", "sideways"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "vip"),
                Map.of("discord-role-id", ROLE, "luckperms-group", "VIP")), warnings::add);

        assertEquals(1, mappings.size());
        assertEquals(3, warnings.size());
    }

    @Test
    void emptyMappingsStayEmpty() {
        assertEquals(0, RoleSyncModule.parseMappings(List.of(), warning -> { }).size());
        assertEquals(0, RoleSyncModule.parseMappings(null, warning -> { }).size());
    }

    @Test
    void directionParsingCoversAliases() {
        assertEquals(RoleSyncModule.Direction.DISCORD_TO_MINECRAFT,
                RoleSyncModule.Direction.parse("discord-to-mc"));
        assertEquals(RoleSyncModule.Direction.MINECRAFT_TO_DISCORD,
                RoleSyncModule.Direction.parse("MC_TO_DISCORD"));
        assertEquals(RoleSyncModule.Direction.BOTH, RoleSyncModule.Direction.parse("bidirectional"));
        assertEquals(RoleSyncModule.Direction.DISCORD_TO_MINECRAFT, RoleSyncModule.Direction.parse(" "));
    }
}
