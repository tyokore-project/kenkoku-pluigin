package jp.tyokore.kenkoku;

import java.util.Objects;
import java.io.IOException;
import java.sql.SQLException;
import jp.tyokore.kenkoku.storage.SqliteStore;
import jp.tyokore.kenkoku.currency.BalanceRepository;
import jp.tyokore.kenkoku.currency.BalanceService;
import jp.tyokore.kenkoku.currency.CurrencySettings;
import jp.tyokore.kenkoku.currency.PlayerBalanceListener;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import jp.tyokore.kenkoku.command.PtpCommand;
import jp.tyokore.kenkoku.command.BalanceAdminCommand;
import jp.tyokore.kenkoku.command.PtsCommand;
import jp.tyokore.kenkoku.point.TeleportPointManager;

public class KenkokuPlugin extends JavaPlugin {
    private TeleportPointManager pointManager;
    private SqliteStore store;
    private BalanceRepository balances;
    private BalanceService balanceService;
    private CurrencySettings currencySettings;

    @Override
    public void onEnable() {
        try {
            PluginCommand ptp = Objects.requireNonNull(getCommand("ptp"), "Missing command in plugin.yml: ptp");
            PluginCommand pts = Objects.requireNonNull(getCommand("pts"), "Missing command in plugin.yml: pts");
            PluginCommand kbalance = Objects.requireNonNull(getCommand("kbalance"), "Missing command in plugin.yml: kbalance");
            saveDefaultConfig();
            currencySettings = CurrencySettings.from(getConfig());
            pointManager = new TeleportPointManager(this);
            store = SqliteStore.open(getDataFolder().toPath());
            balances = new BalanceRepository(store);
            balanceService = new BalanceService(balances);
            PlayerBalanceListener balanceListener = new PlayerBalanceListener(balances, getLogger());
            getServer().getPluginManager().registerEvents(balanceListener, this);
            getServer().getOnlinePlayers().forEach(balanceListener::initialize);
            ptp.setExecutor(new PtpCommand(this, pointManager));
            pts.setExecutor(new PtsCommand(this, pointManager));
            kbalance.setExecutor(new BalanceAdminCommand(balances, balanceService, currencySettings, getLogger()));
            getLogger().info("KenkokuPlugin enabled");
        } catch (IOException | SQLException | RuntimeException e) {
            closeStorage();
            getLogger().log(Level.SEVERE, "KenkokuPlugin initialization failed", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        closeStorage();
        getLogger().info("KenkokuPlugin disabled");
    }

    private void closeStorage() {
        if (store == null) return;
        try {
            store.close();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Failed to close SQLite storage", e);
        }
    }

    public BalanceRepository getBalances() { return balances; }
    public BalanceService getBalanceService() { return balanceService; }
    public CurrencySettings getCurrencySettings() { return currencySettings; }

    public TeleportPointManager getPointManager() {
        return pointManager;
    }
}
