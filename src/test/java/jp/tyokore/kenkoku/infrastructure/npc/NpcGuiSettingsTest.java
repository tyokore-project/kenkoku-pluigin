package jp.tyokore.kenkoku.infrastructure.npc;

import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NpcGuiSettingsTest {
    @Test void defaultsToTheVanillaScreen() {
        assertEquals(NpcGuiType.NORMAL, NpcGuiType.parse(null));
        assertEquals(NpcGuiType.NORMAL, NpcGuiType.parse(" "));
    }

    @Test void readsTheThreeTypesIgnoringCase() {
        assertEquals(NpcGuiType.NORMAL, NpcGuiType.parse("normal"));
        assertEquals(NpcGuiType.SKRIPT, NpcGuiType.parse("Skript"));
        assertEquals(NpcGuiType.ORIGINAL, NpcGuiType.parse("ORIGINAL"));
    }

    @Test void rejectsAnUnknownType() {
        assertThrows(IllegalArgumentException.class, () -> NpcGuiType.parse("chest"));
    }

    @Test void normalizesMissingCommands() {
        var settings = new NpcGuiSettings(NpcGuiType.SKRIPT, null, null);
        assertEquals("", settings.teleportCommand());
        assertEquals("", settings.tradeCommand());
    }
}
