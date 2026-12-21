package jp.tyokore.kenkoku.application.point;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Entry point for the nearby point list that the Skript GUI displays.
 * The GUI script itself is not part of the plugin.
 */
public final class PointListService {
    public record Entry(int id, String name, double x, double y, double z, long fee) {}

    /** The outcome and the fee that was actually charged (0 when nothing was charged). */
    public record Selection(TeleportService.Result result, long fee) {}

    private final NearbyPointQuery nearby;
    private final TeleportPointRepository points;
    private final TeleportService teleports;
    private final Function<String, World> worlds;
    /** The option of the last list shown to a player, so the charge matches what was displayed. */
    private final Map<UUID, NpcFileDefinition.Option> options = new ConcurrentHashMap<>();

    public PointListService(NearbyPointQuery nearby, TeleportPointRepository points,
            TeleportService teleports, Function<String, World> worlds) {
        this.nearby = Objects.requireNonNull(nearby);
        this.points = Objects.requireNonNull(points);
        this.teleports = Objects.requireNonNull(teleports);
        this.worlds = Objects.requireNonNull(worlds);
    }

    /** Points near the player in the same world and dimension; a negative radius means no limit. */
    public List<Entry> list(Player player, double radius) throws SQLException {
        return list(player, radius, NpcFileDefinition.Option.EMPTY);
    }

    public List<Entry> list(Player player, double radius, NpcFileDefinition.Option option)
            throws SQLException {
        Objects.requireNonNull(option);
        options.put(player.getUniqueId(), option);
        Location location = player.getLocation();
        var pricing = TeleportPricing.from(option);
        var stored = search(location, radius);
        var entries = new ArrayList<Entry>();
        for (int index = 0; index < stored.size(); index++) {
            TeleportPoint point = stored.get(index).point();
            entries.add(new Entry(stored.get(index).id(), point.name(), point.x(), point.y(), point.z(),
                    pricing.fee(location, new Location(location.getWorld(), point.x(), point.y(), point.z()),
                            index + 1, point.fee())));
        }
        return entries;
    }

    /**
     * Teleports to a selected point through the shared path. The point is read
     * again, so a change between listing and selecting is validated anew, and
     * the fee uses the option of the list the player saw.
     */
    public Selection select(Player player, int id) throws SQLException {
        var stored = points.find(id).orElseThrow(
                () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + id));
        var point = stored.point();
        World world = worlds.apply(point.world());
        if (world == null) return new Selection(TeleportService.Result.WORLD_NOT_LOADED, 0);
        Location destination = new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        var option = options.getOrDefault(player.getUniqueId(), NpcFileDefinition.Option.EMPTY);
        var pricing = TeleportPricing.from(option);
        long fee = pricing.fee(player.getLocation(), destination, rank(player.getLocation(), option, id), point.fee());
        return new Selection(teleports.teleport(player, point, destination, fee), fee);
    }

    private List<StoredPoint> search(Location location, double radius) throws SQLException {
        World world = location.getWorld();
        return radius < 0
                ? nearby.allInWorld(world.getName(), world.getKey().toString(),
                        location.getX(), location.getY(), location.getZ())
                : nearby.nearby(world.getName(), world.getKey().toString(),
                        location.getX(), location.getY(), location.getZ(), radius);
    }

    private int rank(Location location, NpcFileDefinition.Option option, int id) throws SQLException {
        if (location == null || location.getWorld() == null) return 1;
        var stored = search(location, option.effectivePointRadius());
        for (int index = 0; index < stored.size(); index++) {
            if (stored.get(index).id() == id) return index + 1;
        }
        return 1;
    }
}
