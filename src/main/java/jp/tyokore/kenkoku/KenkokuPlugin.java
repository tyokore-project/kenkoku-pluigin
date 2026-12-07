package jp.tyokore.kenkoku;

import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import jp.tyokore.kenkoku.command.PtpCommand;
import jp.tyokore.kenkoku.command.PtsCommand;
import jp.tyokore.kenkoku.point.TeleportPointManager;

public class KenkokuPlugin extends JavaPlugin {
    private TeleportPointManager pointManager;

    @Override
    public void onEnable() {
        try {
            PluginCommand ptp = Objects.requireNonNull(getCommand("ptp"), "Missing command in plugin.yml: ptp");
            PluginCommand pts = Objects.requireNonNull(getCommand("pts"), "Missing command in plugin.yml: pts");
            pointManager = new TeleportPointManager(this);
            ptp.setExecutor(new PtpCommand(this, pointManager));
            pts.setExecutor(new PtsCommand(this, pointManager));
            getLogger().info("KenkokuPlugin enabled");
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "KenkokuPlugin initialization failed", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        getLogger().info("KenkokuPlugin disabled");
    }

    public TeleportPointManager getPointManager() {
        return pointManager;
    }
}
