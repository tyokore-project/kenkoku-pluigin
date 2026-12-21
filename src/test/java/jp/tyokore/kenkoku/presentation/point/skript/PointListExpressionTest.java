package jp.tyokore.kenkoku.presentation.point.skript;

import java.util.List;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.PointListService.Entry;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PointListExpressionTest {
    private final PointListService service = mock(PointListService.class);
    private final Player player = mock(Player.class);

    @Test void formatsEntriesAndPassesTheArgumentsToTheService() throws Exception {
        when(service.list(player, 10, jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option.EMPTY))
                .thenReturn(List.of(new Entry(1, "spawn", 10, 64, -3, 1000)));

        assertArrayEquals(new String[] {"1|spawn|10.0|64.0|-3.0|1000"},
                PointListExpression.entries(service, player, 10));
        verify(service).list(player, 10, jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option.EMPTY);
    }

    @Test void returnsAnEmptyListWhenNothingIsNearby() throws Exception {
        when(service.list(player, 1, jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Option.EMPTY))
                .thenReturn(List.of());
        assertArrayEquals(new String[0], PointListExpression.entries(service, player, 1));
    }
}
