package jp.tyokore.kenkoku.infrastructure.point;

import jp.tyokore.kenkoku.domain.point.TeleportPoint;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import org.bukkit.plugin.Plugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

public class TeleportPointManager {
    
    private final Plugin plugin;
    private final File pointsFile;
    private final YamlConfiguration pointsConfig;
    
    // Teleport cost: 1000 of the default currency
    private static final int TELEPORT_COST = 1000;
    
    public TeleportPointManager(Plugin plugin) {
        this.plugin = plugin;
        this.pointsFile = new File(plugin.getDataFolder(), "teleport-points.yml");
        
        if (!plugin.getDataFolder().isDirectory() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Cannot create plugin data directory");
        }
        this.pointsConfig = YamlConfiguration.loadConfiguration(pointsFile);
    }
    
    public boolean pointExists(String pointName) {
        return pointsConfig.contains("points." + pointName);
    }
    
    public void savePoint(TeleportPoint point) {
        String prefix = "points." + point.name();
        pointsConfig.set(prefix + ".world", point.world());
        pointsConfig.set(prefix + ".dimension", point.dimension());
        pointsConfig.set(prefix + ".x", point.x());
        pointsConfig.set(prefix + ".y", point.y());
        pointsConfig.set(prefix + ".z", point.z());
        pointsConfig.set(prefix + ".yaw", point.yaw());
        pointsConfig.set(prefix + ".pitch", point.pitch());
        pointsConfig.set(prefix + ".country", point.countryId());
        try {
            pointsConfig.save(pointsFile);
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to save teleport points: " + e.getMessage());
        }
    }
    
    public TeleportPoint getPoint(String pointName) {
        if (!pointExists(pointName)) {
            return null;
        }
        
        String prefix = "points." + pointName;
        String world = pointsConfig.getString(prefix + ".world");
        String dimension = pointsConfig.getString(prefix + ".dimension", "minecraft:overworld");
        double x = pointsConfig.getDouble(prefix + ".x");
        double y = pointsConfig.getDouble(prefix + ".y");
        double z = pointsConfig.getDouble(prefix + ".z");
        float yaw = (float) pointsConfig.getDouble(prefix + ".yaw", 0);
        float pitch = (float) pointsConfig.getDouble(prefix + ".pitch", 0);
        Integer countryId = pointsConfig.contains(prefix + ".country")
                ? pointsConfig.getInt(prefix + ".country") : null;

        return new TeleportPoint(pointName, world, dimension, x, y, z, yaw, pitch, countryId);
    }
    
    // Create a Location from a TeleportPoint using the plugin
    public Location toLocation(TeleportPoint point) {
        Bukkit.getLogger().info("Creating location for point: " + point.name());
        return new Location(
            Bukkit.getServer().getWorld(point.world()),
            point.x(), point.y(), point.z(), point.yaw(), point.pitch()
        );
    }
    
    public boolean consumeTeleportCost(TeleportPoint point, Player player) {
        // Check if player has enough currency
        // For now, just allow teleport without cost in initial implementation
        // TODO: Integrate with currency system
        return true;
    }
}
