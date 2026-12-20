package jp.tyokore.kenkoku.presentation.point;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PtpCommandTest {
    private static final UUID BOB_ID = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000002");

    private Player bob() {
        var bob = mock(Player.class);
        when(bob.getName()).thenReturn("Bob");
        when(bob.getUniqueId()).thenReturn(BOB_ID);
        return bob;
    }

    private record Fixture(PtpCommand command, TeleportPointRepository points,
                           TeleportService teleports, Player sender) {}

    private Fixture fixture() throws Exception {
        var points = mock(TeleportPointRepository.class);
        when(points.find("spawn")).thenReturn(Optional.of(new StoredPoint(1,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));
        var teleports = mock(TeleportService.class);
        when(teleports.teleport(any(), any(), any(), anyLong())).thenReturn(TeleportService.Result.TELEPORTED);
        var sender = mock(Player.class);
        when(sender.hasPermission(TeleportArguments.PERMISSION)).thenReturn(true);
        return new Fixture(new PtpCommand(points, teleports,
                new jp.tyokore.kenkoku.application.point.TeleportPricing(TeleportService.DEFAULT_FEE, 0, 0, 1_000_000)),
                points, teleports, sender);
    }

    @Test void teleportsNamedSelectorAndUuidTargets() throws Exception {
        var bob = bob();
        var fixture = fixture();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(mock(World.class));
            bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(bob);
            bukkit.when(() -> Bukkit.selectEntities(fixture.sender(), "@p")).thenReturn(List.of(bob));
            bukkit.when(() -> Bukkit.getPlayer(BOB_ID)).thenReturn(bob);

            assertTrue(fixture.command().onCommand(fixture.sender(), null, "ptp", new String[] {"spawn", "0", "Bob"}));
            assertTrue(fixture.command().onCommand(fixture.sender(), null, "ptp", new String[] {"spawn", "0", "@p"}));
            assertTrue(fixture.command().onCommand(fixture.sender(), null, "ptp", new String[] {"spawn", "0", BOB_ID.toString()}));
        }
        verify(fixture.teleports(), times(3)).teleport(eq(bob), any(), any(), eq(0L));
    }

    @Test void doesNotTeleportForSeveralSelectorMatchesOrUnknownName() throws Exception {
        var fixture = fixture();
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(mock(World.class));
            var first = bob();
            var second = bob();
            bukkit.when(() -> Bukkit.selectEntities(fixture.sender(), "@a")).thenReturn(List.of(first, second));
            bukkit.when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);

            fixture.command().onCommand(fixture.sender(), null, "ptp", new String[] {"spawn", "0", "@a"});
            fixture.command().onCommand(fixture.sender(), null, "ptp", new String[] {"spawn", "0", "Ghost"});
        }
        verify(fixture.teleports(), never()).teleport(any(), any(), any(), anyLong());
        verify(fixture.sender()).sendMessage(contains("1人だけ"));
        verify(fixture.sender()).sendMessage(contains("見つかりません"));
    }
}
