package jp.tyokore.kenkoku.application.point;

import java.nio.file.Path;
import java.util.UUID;
import jp.tyokore.kenkoku.application.point.TeleportValidator.Result;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeleportValidatorTest {
    @TempDir Path directory;

    private final World world = mock(World.class);
    private final TeleportPoint point = new TeleportPoint("spawn", "world", "minecraft:overworld",
            0, 64, 0, 0, 0, null);

    @Test void checksWorldDimensionAmountAndBalance() throws Exception {
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var player = UUID.randomUUID();
            balances.deposit(player, 10);
            var validator = new TeleportValidator(balances, name -> name.equals("world") ? world : null);

            assertEquals(Result.OK, validator.validate(point, 10, player));
            assertEquals(Result.INSUFFICIENT_BALANCE, validator.validate(point, 11, player));
            assertEquals(Result.INVALID_AMOUNT, validator.validate(point, -1, player));
            assertEquals(Result.WORLD_NOT_LOADED, validator.validate(
                    new TeleportPoint("spawn", "missing", "minecraft:overworld", 0, 0, 0, 0, 0, null), 0, player));
            assertEquals(Result.DIMENSION_MISMATCH, validator.validate(
                    new TeleportPoint("spawn", "world", "minecraft:the_nether", 0, 0, 0, 0, 0, null), 0, player));
        }
    }
}
