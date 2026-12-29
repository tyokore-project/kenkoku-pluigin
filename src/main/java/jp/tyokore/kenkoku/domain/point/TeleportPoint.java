package jp.tyokore.kenkoku.domain.point;

/**
 * A saved teleport destination. World and dimension are kept apart from the
 * coordinates, so the same coordinates in another world are a different point.
 */
public record TeleportPoint(String name, String world, String dimension,
                            double x, double y, double z, float yaw, float pitch, Integer countryId, long fee) {
    public TeleportPoint(String name, String world, String dimension,
            double x, double y, double z, float yaw, float pitch, Integer countryId) {
        this(name, world, dimension, x, y, z, yaw, pitch, countryId, 0);
    }

    public TeleportPoint {
        if (fee < 0) throw new IllegalArgumentException("Point fee must be non-negative");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Point name is required");
        if (world == null || world.isBlank()) throw new IllegalArgumentException("World name is required");
        if (dimension == null || !dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Dimension must be a namespaced key");
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("Point coordinates must be finite");
        }
        if (countryId != null && countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
    }

    public boolean in(String world, String dimension) {
        return this.world.equals(world) && this.dimension.equals(dimension);
    }
}
