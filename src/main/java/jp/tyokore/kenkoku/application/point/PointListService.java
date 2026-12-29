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
    /** Fees shown by the last list, keyed by point, so a click charges exactly that fee. */
    private record Quote(long total, TeleportPoint listed) {
        boolean matches(TeleportPoint current) {
            return listed.name().equals(current.name()) && listed.in(current.world(), current.dimension())
                    && listed.x() == current.x() && listed.y() == current.y() && listed.z() == current.z();
        }
    }
    private final Map<UUID, Map<Integer, Quote>> shownFees = new ConcurrentHashMap<>();

    public PointListService(NearbyPointQuery nearby, TeleportPointRepository points,
            TeleportService teleports, Function<String, World> worlds) {
        this.nearby = Objects.requireNonNull(nearby);
        this.points = Objects.requireNonNull(points);
        this.teleports = Objects.requireNonNull(teleports);
        this.worlds = Objects.requireNonNull(worlds);
    }

    /**
     * Points near the player in the same world and dimension; a negative radius
     * means no limit. This display-only variant does not change the option or
     * the fees used by a later click.
     */
    public List<Entry> list(Player player, double radius) throws SQLException {
        return entries(player, radius, NpcFileDefinition.Option.EMPTY, false);
    }

    public List<Entry> list(Player player, double radius, NpcFileDefinition.Option option)
            throws SQLException {
        Objects.requireNonNull(option);
        return entries(player, radius, option, true);
    }

    private List<Entry> entries(Player player, double radius, NpcFileDefinition.Option option,
            boolean remember) throws SQLException {
        if (remember) options.put(player.getUniqueId(), option);
        Location location = player.getLocation();
        var pricing = TeleportPricing.from(option);
        var stored = search(location, radius);
        var entries = new ArrayList<Entry>();
        var fees = new java.util.HashMap<Integer, Quote>();
        for (int index = 0; index < stored.size(); index++) {
            TeleportPoint point = stored.get(index).point();
            long fee = pricing.fee(location, new Location(location.getWorld(), point.x(), point.y(), point.z()),
                    index + 1, point.fee());
            entries.add(new Entry(stored.get(index).id(), point.name(), point.x(), point.y(), point.z(), fee));
            fees.put(stored.get(index).id(), new Quote(fee, point));
        }
        if (remember) shownFees.put(player.getUniqueId(), fees);
        return entries;
    }

    /**
     * Teleports to a selected point through the shared path. The point is read
     * again, so a change between listing and selecting is validated anew, and
     * the fee uses the option of the list the player saw.
     */
    public Selection select(Player player, int id) throws SQLException {
        var stored = points.find(id).orElseThrow(
                () -> new IllegalArgumentException("そのポイントは見つかりませんでした。"));
        var point = stored.point();
        var fees = shownFees.get(player.getUniqueId());
        // The list the player saw decides what is selectable and at what fee.
        if (fees != null && !fees.containsKey(id)) {
            throw new IllegalArgumentException("そのポイントは一覧にありませんでした。");
        }
        World world = worlds.apply(point.world());
        if (world == null) return new Selection(TeleportService.Result.WORLD_NOT_LOADED, 0);
        Location destination = new Location(world, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        // Charge the fee the player saw; only fall back to a fresh calculation without a shown list.
        Quote shown = fees == null ? null : fees.get(id);
        if (shown != null && !shown.matches(point))
            throw new IllegalArgumentException("ポイントが変更されました。一覧を開き直してください。");
        long fee = shown != null ? shown.total()
                : TeleportPricing.from(options.getOrDefault(player.getUniqueId(), NpcFileDefinition.Option.EMPTY))
                        .fee(player.getLocation(), destination, 1, point.fee());
        long share = shown == null ? point.fee() : shown.listed().fee();
        var result = share == 0 ? teleports.teleport(player, point, destination, fee)
                : teleports.teleport(player, point, destination, fee, share);
        // Keep the list after a failed attempt so a retry charges exactly what was displayed.
        if (fees != null && charged(result)) shownFees.remove(player.getUniqueId());
        return new Selection(result, fee);
    }

    /** Drops the list and option remembered for a player, e.g. when the player quits. */
    public void forget(UUID player) {
        options.remove(player);
        shownFees.remove(player);
    }

    private static boolean charged(TeleportService.Result result) {
        return result == TeleportService.Result.TELEPORTED
                || result == TeleportService.Result.UNCHARGED_MOVE
                || result == TeleportService.Result.UNCERTAIN_CHARGE;
    }

    private List<StoredPoint> search(Location location, double radius) throws SQLException {
        World world = location.getWorld();
        return radius < 0
                ? nearby.allInWorld(world.getName(), world.getKey().toString(),
                        location.getX(), location.getY(), location.getZ())
                : nearby.nearby(world.getName(), world.getKey().toString(),
                        location.getX(), location.getY(), location.getZ(), radius);
    }

}
