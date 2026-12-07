package jp.tyokore.kenkoku.infrastructure.point;

import jp.tyokore.kenkoku.domain.point.TeleportPoint;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import jp.tyokore.kenkoku.KenkokuPlugin;
import jp.tyokore.kenkoku.presentation.point.PtpCommand;
import jp.tyokore.kenkoku.presentation.point.PtsCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

public class TeleportPointManager {
    
    private final KenkokuPlugin plugin;
    private final File pointsFile;
    private final YamlConfiguration pointsConfig;
    
    // Teleport cost: 1000 of the default currency
    private static final int TELEPORT_COST = 1000;
    
    public TeleportPointManager(KenkokuPlugin plugin) {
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
        pointsConfig.set("points." + point.getName() + ".world", point.getWorld());
        pointsConfig.set("points." + point.getName() + ".x", point.getX());
        pointsConfig.set("points." + point.getName() + ".y", point.getY());
        pointsConfig.set("points." + point.getName() + ".z", point.getZ());
        pointsConfig.set("points." + point.getName() + ".country", point.getCountry());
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
        
        String world = pointsConfig.getString("points." + pointName + ".world");
        double x = pointsConfig.getDouble("points." + pointName + ".x");
        double y = pointsConfig.getDouble("points." + pointName + ".y");
        double z = pointsConfig.getDouble("points." + pointName + ".z");
        String country = pointsConfig.getString("points." + pointName + ".country");
        
        return new TeleportPoint(pointName, x, y, z, world, country);
    }
    
    // Create a Location from a TeleportPoint using the plugin
    public Location toLocation(TeleportPoint point) {
        Bukkit.getLogger().info("Creating location for point: " + point.getName());
        return new Location(
            Bukkit.getServer().getWorld(point.getWorld()),
            point.getX(), point.getY(), point.getZ()
        );
    }
    
    public boolean consumeTeleportCost(TeleportPoint point, Player player) {
        // Check if player has enough currency
        // For now, just allow teleport without cost in initial implementation
        // TODO: Integrate with currency system
        return true;
    }
}
