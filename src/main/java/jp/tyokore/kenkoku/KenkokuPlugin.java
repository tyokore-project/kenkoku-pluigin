package jp.tyokore.kenkoku;

import org.bukkit.plugin.java.JavaPlugin;
import jp.tyokore.kenkoku.command.PtpCommand;
import jp.tyokore.kenkoku.command.PtsCommand;
import jp.tyokore.kenkoku.point.TeleportPointManager;

public class KenkokuPlugin extends JavaPlugin {

    private TeleportPointManager pointManager;

    @Override
    public void onEnable() {
        getLogger().info("KenkokuPlugin enabled");
        
        // Initialize point manager
        this.pointManager = new TeleportPointManager(this);
        
        // Register commands
        getCommand("ptp").setExecutor(new PtpCommand(this, pointManager));
        getCommand("pts").setExecutor(new PtsCommand(this, pointManager));
    }

    @Override
    public void onDisable() {
        getLogger().info("KenkokuPlugin disabled");
    }

    public TeleportPointManager getPointManager() {
        return pointManager;
    }
}