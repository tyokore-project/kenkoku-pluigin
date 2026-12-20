package jp.tyokore.kenkoku.application.point;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Entry point for the nearby point list that the Skript GUI displays.
 * The GUI script itself is not part of the plugin.
 */
public final class PointListService {
    public record Entry(int id, String name, double x, double y, double z, long fee) {}

    private final NearbyPointQuery nearby;
    private final TeleportPointRepository points;
    private final TeleportService teleports;
    private final Function<String, World> worlds;
    private final TeleportPricing pricing;

    public PointListService(NearbyPointQuery nearby, TeleportPointRepository points,
            TeleportService teleports, Function<String, World> worlds, TeleportPricing pricing) {
        this.nearby = Objects.requireNonNull(nearby);
        this.points = Objects.requireNonNull(points);
        this.teleports = Objects.requireNonNull(teleports);
        this.worlds = Objects.requireNonNull(worlds);
        this.pricing = Objects.requireNonNull(pricing);
    }

    /** Points near the player in the same world and dimension, with the default fee. */
    public List<Entry> list(Player player, double radius) throws SQLException {
        Location location = player.getLocation();
        return nearby.nearby(location.getWorld().getName(), location.getWorld().getKey().toString(),
                        location.getX(), location.getY(), location.getZ(), radius)
                .stream()
                .map(stored -> new Entry(stored.id(), stored.point().name(),
                        stored.point().x(), stored.point().y(), stored.point().z(),
                        pricing.fee(location, new Location(location.getWorld(),
                                stored.point().x(), stored.point().y(), stored.point().z()))))
                .toList();
    }

    /**
     * Teleports to a selected point through the shared path. The point is read
     * again, so a change between listing and selecting is validated anew.
     */
    /** The outcome and the fee that was actually charged (0 when nothing was charged). */
    public record Selection(TeleportService.Result result, long fee) {}

    public Selection select(Player player, int id) throws SQLException {
        var stored = points.find(id).orElseThrow(
                () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + id));
        var point = stored.point();
        World world = worlds.apply(point.world());
        if (world == null) return new Selection(TeleportService.Result.WORLD_NOT_LOADED, 0);
        Location destination = new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        long fee = pricing.fee(player.getLocation(), destination);
        return new Selection(teleports.teleport(player, point, destination, fee), fee);
    }
}
