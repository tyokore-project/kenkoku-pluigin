package jp.tyokore.kenkoku.application.point;

import java.nio.file.Path;
import java.util.UUID;
import jp.tyokore.kenkoku.application.point.TeleportService.Result;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeleportServiceTest {
    @TempDir Path directory;

    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final Location destination = new Location(mock(World.class), 0, 64, 0);
    private final TeleportPoint point = new TeleportPoint("spawn", "world", "minecraft:overworld",
            0, 0, 0, 0, 0, null);
    private final TeleportValidator validator = mock(TeleportValidator.class);
    private final java.util.logging.Logger logger = mock(java.util.logging.Logger.class);

    @BeforeEach void id() {
        when(player.getUniqueId()).thenReturn(id);
    }

    @Test void chargesOnlyAfterASuccessfulMove() throws Exception {
        when(validator.validate(point, 10, id)).thenReturn(TeleportValidator.Result.OK);
        when(player.teleport(destination)).thenReturn(true);
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 20);

            assertEquals(Result.TELEPORTED, new TeleportService(balances, validator, logger)
                    .teleport(player, point, destination, 10));

            assertEquals(10, balances.get(id));
        }
    }

    @Test void doesNotChargeWhenTheMoveIsRejectedOrThrows() throws Exception {
        when(validator.validate(point, 10, id)).thenReturn(TeleportValidator.Result.OK);
        when(player.teleport(destination)).thenReturn(false).thenThrow(new IllegalStateException("plugin moved it"));
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.deposit(id, 20);
            var service = new TeleportService(balances, validator, logger);

            assertEquals(Result.TELEPORT_REJECTED, service.teleport(player, point, destination, 10));
            assertEquals(Result.TELEPORT_REJECTED, service.teleport(player, point, destination, 10));
            assertEquals(20, balances.get(id));
        }
    }

    @Test void doesNotMoveWhenValidationFails() throws Exception {
        when(validator.validate(point, 10, id)).thenReturn(TeleportValidator.Result.INSUFFICIENT_BALANCE);
        try (var store = JdbcStore.open(directory)) {
            var service = new TeleportService(new BalanceRepository(store), validator, logger);
            assertEquals(Result.INSUFFICIENT_BALANCE, service.teleport(player, point, destination, 10));
            verify(player, never()).teleport(any(Location.class));
        }
    }

    @Test void reportsUnchargedAndUncertainMoves() throws Exception {
        when(validator.validate(point, 10, id)).thenReturn(TeleportValidator.Result.OK);
        when(player.teleport(destination)).thenReturn(true);
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var service = new TeleportService(balances, validator, logger);

            assertEquals(Result.UNCHARGED_MOVE, service.teleport(player, point, destination, 10));
            verify(logger).warning(contains("without charge"));
            store.close();
            assertEquals(Result.UNCERTAIN_CHARGE, service.teleport(player, point, destination, 10));
            verify(logger).log(eq(java.util.logging.Level.SEVERE), contains("uncertain"), any(java.sql.SQLException.class));
        }
    }
}
