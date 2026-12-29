package jp.tyokore.kenkoku.presentation.territory;

import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.territory.Territories;
import jp.tyokore.kenkoku.infrastructure.territory.Territories.Plot;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class TerritoryGuardTest {
    private final Territories lands = mock(Territories.class);
    private final TerritoryGuard guard = new TerritoryGuard(lands, mock(Logger.class));
    private final UUID actor = UUID.randomUUID();
    private final Player player = mock(Player.class);
    private final Block block = mock(Block.class);
    private final World world = mock(World.class);
    private final Plot plot = new Plot("w", "minecraft:overworld", -1, 0);

    TerritoryGuardTest() {
        when(world.getName()).thenReturn("w");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(block.getLocation()).thenReturn(new Location(world, -1, 64, 0));
        when(player.getUniqueId()).thenReturn(actor);
    }

    @Test void protectsBucketTargetAcrossBoundary() throws Exception {
        var empty = mock(PlayerBucketEmptyEvent.class);
        when(empty.getPlayer()).thenReturn(player);
        when(empty.getBlock()).thenReturn(block);
        guard.onBucketEmpty(empty);
        verify(empty).setCancelled(true);
        when(lands.canBuild(actor, plot)).thenReturn(true);
        var fill = mock(PlayerBucketFillEvent.class);
        when(fill.getPlayer()).thenReturn(player);
        when(fill.getBlock()).thenReturn(block);
        guard.onBucketFill(fill);
        verify(fill, never()).setCancelled(true);
    }

    @Test void multiPlaceCannotExtendIntoProtectedLand() throws Exception {
        var event = mock(BlockMultiPlaceEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlockPlaced()).thenReturn(block);
        when(lands.canBuild(actor, plot)).thenReturn(true);
        var across = mock(BlockState.class);
        when(across.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(event.getReplacedBlockStates()).thenReturn(java.util.List.of(across));
        guard.onBlockPlace(event);
        verify(event).setCancelled(true);
    }

    @Test void cancelsOnSqlErrorBlockBreak() throws Exception {
        var event = mock(BlockBreakEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlock()).thenReturn(block);
        when(lands.canBuild(actor, plot)).thenThrow(new SQLException());
        guard.onBlockBreak(event);
        verify(event).setCancelled(true);
    }

    @Test void showsCountryAsSubtitleAndNeverBlocksPassage() throws Exception {
        var event = mock(PlayerTeleportEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getFrom()).thenReturn(new Location(world, 0, 64, 0));
        when(event.getTo()).thenReturn(new Location(world, -1, 64, 0));
        when(lands.owner(plot)).thenReturn(Optional.of(new Territories.Owner(1, "国"))).thenThrow(new SQLException());
        guard.onPlayerTeleport(event);
        guard.onPlayerMove(event);
        verify(player).showTitle(Title.title(Component.empty(), Component.text("国")));
        verify(event, never()).setCancelled(true);
    }

    @Test void showsUnclaimedLandAsSubtitleOnExit() throws Exception {
        var event = mock(PlayerMoveEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getFrom()).thenReturn(new Location(world, -1, 64, 0));
        when(event.getTo()).thenReturn(new Location(world, 0, 64, 0));
        when(lands.owner(plot)).thenReturn(Optional.of(new Territories.Owner(1, "国")));
        guard.onPlayerMove(event);
        verify(player).showTitle(Title.title(Component.empty(), Component.text("未取得地")));
    }
}
