package jp.tyokore.kenkoku.presentation.point;

import java.util.Optional;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.presentation.point.TeleportArguments.Parsed;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeleportArgumentsTest {
    private final TeleportPointRepository points = mock(TeleportPointRepository.class);
    private final Player player = mock(Player.class);
    private final StoredPoint stored = new StoredPoint(1,
            new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null));

    @Test void defaultsTheFeeForPlayers() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);
        when(points.find("spawn")).thenReturn(Optional.of(stored));

        // No explicit fee: the distance pricing decides.
        assertEquals(new Parsed(stored, null, null),
                TeleportArguments.parse(player, new String[] {"spawn"}, points));
    }

    @Test void rejectsFeesAndTargetsForPlayers() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> TeleportArguments.parse(player, new String[] {"spawn", "0"}, points));
        assertThrows(IllegalArgumentException.class,
                () -> TeleportArguments.parse(player, new String[] {"spawn", "1000", "Bob"}, points));
    }

    @Test void letsOperatorsPickAFeeAndTargetWithinRange() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(points.find("spawn")).thenReturn(Optional.of(stored));

        assertEquals(new Parsed(stored, 0L, "Bob"),
                TeleportArguments.parse(player, new String[] {"spawn", "0", "Bob"}, points));
    }

    @Test void rejectsNegativeAndTooLargeFees() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(points.find("spawn")).thenReturn(Optional.of(stored));

        assertThrows(IllegalArgumentException.class,
                () -> TeleportArguments.parse(player, new String[] {"spawn", "-1"}, points));
        assertThrows(IllegalArgumentException.class,
                () -> TeleportArguments.parse(player, new String[] {"spawn", String.valueOf(TeleportArguments.MAX_FEE + 1)}, points));
    }

    @Test void rejectsUnknownPoints() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);
        when(points.find("ghost")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> TeleportArguments.parse(player, new String[] {"ghost"}, points));
    }
}
