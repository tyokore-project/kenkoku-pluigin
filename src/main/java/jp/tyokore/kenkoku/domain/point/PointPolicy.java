package jp.tyokore.kenkoku.domain.point;

import java.util.UUID;

public final class PointPolicy {

    private PointPolicy() {}

    public static boolean canPlace(Integer nationality, Integer territory) {
        return territory == null || territory.equals(nationality);
    }

    public static boolean tooClose(TeleportPoint a, TeleportPoint b) {
        if (!a.world().equals(b.world()) || !a.dimension().equals(b.dimension())) {
            return false;
        }
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return distance < 50.0;
    }

    public static boolean owns(UUID actor, UUID owner) {
        if (actor == null || owner == null) return false;
        return actor.equals(owner);
    }
}