package jp.tyokore.kenkoku.domain.point;

public class TeleportPoint {
    private final String name;
    private final double x, y, z;
    private final String world;
    private final String country; // null for world/global

    public TeleportPoint(String name, double x, double y, double z, String world, String country) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.world = world;
        this.country = country;
    }

    public String getName() {
        return name;
    }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public String getWorld() { return world; }
    public String getCountry() { return country; }

    // Location creation is handled by the manager using plugin reference
    public String worldName() { return world; }
}