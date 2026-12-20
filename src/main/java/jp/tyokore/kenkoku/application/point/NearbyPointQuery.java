package jp.tyokore.kenkoku.application.point;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;

/** Finds the saved points around a position, in the same world and dimension. */
public final class NearbyPointQuery {
    private final TeleportPointRepository points;

    public NearbyPointQuery(TeleportPointRepository points) {
        this.points = Objects.requireNonNull(points);
    }

    /**
     * Points within {@code radius} blocks of the position, height included,
     * ordered by distance. A point exactly on the radius is included.
     */
    public List<StoredPoint> nearby(String world, String dimension, double x, double y, double z, double radius)
            throws SQLException {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Position must be finite");
        }
        if (!Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Radius must be non-negative");
        double limit = radius * radius;
        return points.all().stream()
                .filter(stored -> stored.point().in(world, dimension))
                .map(stored -> new Distant(stored, distanceSquared(stored, x, y, z)))
                .filter(distant -> distant.squared() <= limit)
                .sorted(Comparator.comparingDouble(Distant::squared))
                .map(Distant::point)
                .toList();
    }

    /** Every point in the same world and dimension, ordered by distance (no radius limit). */
    public List<StoredPoint> allInWorld(String world, String dimension, double x, double y, double z)
            throws SQLException {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Position must be finite");
        }
        return points.all().stream()
                .filter(stored -> stored.point().in(world, dimension))
                .map(stored -> new Distant(stored, distanceSquared(stored, x, y, z)))
                .sorted(Comparator.comparingDouble(Distant::squared))
                .map(Distant::point)
                .toList();
    }

    private record Distant(StoredPoint point, double squared) {}

    private static double distanceSquared(StoredPoint stored, double x, double y, double z) {
        var point = stored.point();
        double dx = point.x() - x;
        double dy = point.y() - y;
        double dz = point.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
