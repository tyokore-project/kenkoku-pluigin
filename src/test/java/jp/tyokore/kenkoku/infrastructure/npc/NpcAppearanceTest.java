package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import org.bukkit.entity.Villager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcAppearanceTest {
    @Test void mapsStoredDefinitionFields() {
        var definition = new NpcFileDefinition(1, "Trader", NpcFileDefinition.Type.TRADE, "skin-x", 3, "farmer",
                List.of());
        assertEquals(new NpcAppearance("skin-x", 3, "farmer"), NpcAppearance.from(definition));
        assertEquals(new NpcAppearance(null, 1, null), NpcAppearance.from(new NpcFileDefinition(2, "Plain",
                NpcFileDefinition.Type.TRADE, null, 1, null, List.of())));
    }

    @Test void appliesLevelAndLeavesSkinAndProfessionAloneWhenAbsent() {
        Villager villager = mock(Villager.class);
        new NpcAppearance(null, 4, null).apply(villager);
        verify(villager).setVillagerLevel(4);
        verify(villager, never()).setProfession(any());
        verify(villager, never()).setVillagerType(any());
    }

    @Test void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new NpcAppearance(null, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new NpcAppearance(null, 6, null));
        assertThrows(IllegalArgumentException.class, () -> new NpcAppearance(" ", 1, null));
        assertThrows(IllegalArgumentException.class, () -> new NpcAppearance(null, 1, " "));
    }
}
