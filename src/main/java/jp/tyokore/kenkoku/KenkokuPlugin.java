package jp.tyokore.kenkoku;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.io.IOException;
import java.sql.SQLException;
import java.nio.file.Files;
import java.nio.file.Path;
import jp.tyokore.kenkoku.infrastructure.storage.DatabaseMigrator;
import jp.tyokore.kenkoku.infrastructure.storage.DatabaseSettings;
import jp.tyokore.kenkoku.infrastructure.storage.DefinitionFolders;
import jp.tyokore.kenkoku.infrastructure.storage.StorageShutdown;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.application.currency.BalanceService;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.presentation.currency.PlayerBalanceListener;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.Configuration;
import org.bukkit.plugin.java.JavaPlugin;
import jp.tyokore.kenkoku.infrastructure.territory.*;
import jp.tyokore.kenkoku.presentation.territory.*;
import jp.tyokore.kenkoku.presentation.point.PtpCommand;
import jp.tyokore.kenkoku.presentation.currency.BalanceAdminCommand;
import jp.tyokore.kenkoku.presentation.point.PtsCommand;
import jp.tyokore.kenkoku.presentation.point.MyPointCommand;
import jp.tyokore.kenkoku.presentation.point.PointRegistrationMenu;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPointRepository;
import jp.tyokore.kenkoku.presentation.point.PointListCommand;
import jp.tyokore.kenkoku.application.point.NearbyPointQuery;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.application.point.TeleportValidator;
import jp.tyokore.kenkoku.presentation.point.skript.KenkokuSkriptAddon;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnCommand;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener;
import jp.tyokore.kenkoku.presentation.npc.NpcPlacementListener;
import jp.tyokore.kenkoku.presentation.npc.NpcUpdateCommand;
import jp.tyokore.kenkoku.presentation.npc.KUpdateCommand;
import jp.tyokore.kenkoku.presentation.npc.TeleportNpcListener;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog;
import jp.tyokore.kenkoku.presentation.point.PointMerchantListener;
import jp.tyokore.kenkoku.presentation.point.PointSelection;
import jp.tyokore.kenkoku.presentation.item.OriginalItemGiveCommand;
import jp.tyokore.kenkoku.presentation.item.EmbeddedCommandCommand;
import jp.tyokore.kenkoku.presentation.item.KItemCommand;
import jp.tyokore.kenkoku.presentation.npc.NpcTradeListener;
import jp.tyokore.kenkoku.presentation.trade.MerchantTradeListener;
import jp.tyokore.kenkoku.presentation.trade.TradeTicketListener;
import jp.tyokore.kenkoku.presentation.currency.WalletUseListener;
import jp.tyokore.kenkoku.presentation.currency.BanknoteUseListener;
import jp.tyokore.kenkoku.presentation.currency.WalletBalanceDisplay;
import org.bukkit.entity.Player;
import jp.tyokore.kenkoku.application.currency.WalletService;
import jp.tyokore.kenkoku.application.currency.BanknoteService;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.presentation.npc.NpcInteractionListener;
import jp.tyokore.kenkoku.presentation.trade.StoredTradeProcessor;
import jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.presentation.organization.OrganizationCommand;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;
import jp.tyokore.kenkoku.presentation.treasury.TreasuryCommand;
import jp.tyokore.kenkoku.presentation.country.CountryAdminCommand;
import jp.tyokore.kenkoku.presentation.recovery.RecoveryAdminCommand;
import jp.tyokore.kenkoku.presentation.country.CountryUpdateCommand;
import jp.tyokore.kenkoku.presentation.country.NationalityAdminCommand;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.infrastructure.country.CountryDefinitionWriter;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationRepository;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.presentation.country.CountryManagementListener;
import jp.tyokore.kenkoku.presentation.country.CountryInvitationListener;
import jp.tyokore.kenkoku.presentation.country.skript.CountrySkript;
import jp.tyokore.kenkoku.presentation.item.skript.ItemExpression;
import jp.tyokore.kenkoku.presentation.trade.skript.TradeSkript;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandExecutor;
import jp.tyokore.kenkoku.application.item.AcquisitionTracker;
import jp.tyokore.kenkoku.presentation.item.ItemTriggerListener;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.application.npc.DefinitionReferenceValidator;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.infrastructure.npc.NpcRefreshLoader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.role.RoleDefinitionReader;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;
import jp.tyokore.kenkoku.infrastructure.role.RoleSettings;
import jp.tyokore.kenkoku.presentation.role.RoleAdminCommand;
import jp.tyokore.kenkoku.presentation.role.RolePermissionApplier;

public class KenkokuPlugin extends JavaPlugin {
    private JdbcStore store;
    private StorageShutdown shutdown;
    private TradeRecovery tradeRecovery;
    private BanknoteRecovery banknoteRecovery;
    private BalanceRepository balances;
    private BalanceService balanceService;
    private CurrencySettings currencySettings;
    private RolePermissionApplier roleApplier;
    private RoleService roleService;

    @Override
    public void onEnable() {
        try {
            PluginCommand ptp = Objects.requireNonNull(getCommand("ptp"), "Missing command in plugin.yml: ptp");
            PluginCommand pts = Objects.requireNonNull(getCommand("pts"), "Missing command in plugin.yml: pts");
            PluginCommand kbalance = Objects.requireNonNull(getCommand("kbalance"), "Missing command in plugin.yml: kbalance");
            PluginCommand npcspawn = Objects.requireNonNull(getCommand("npcspawn"), "Missing command in plugin.yml: npcspawn");
            PluginCommand npcupdate = Objects.requireNonNull(getCommand("npcupdate"), "Missing command in plugin.yml: npcupdate");
            PluginCommand kupdate = Objects.requireNonNull(getCommand("kupdate"), "Missing command in plugin.yml: kupdate");
            PluginCommand kitem = Objects.requireNonNull(getCommand("kitem"), "Missing command in plugin.yml: kitem");
            PluginCommand kembed = Objects.requireNonNull(getCommand("kembed"), "Missing command in plugin.yml: kembed");
            PluginCommand treasury = Objects.requireNonNull(getCommand("treasury"), "Missing command in plugin.yml: treasury");
            PluginCommand korg = Objects.requireNonNull(getCommand("korg"), "Missing command in plugin.yml: korg");
            PluginCommand kcountry = Objects.requireNonNull(getCommand("kcountry"), "Missing command in plugin.yml: kcountry");
            PluginCommand knationality = Objects.requireNonNull(getCommand("knationality"), "Missing command in plugin.yml: knationality");
            PluginCommand ptlist = Objects.requireNonNull(getCommand("ptlist"), "Missing command in plugin.yml: ptlist");
            PluginCommand krecovery = Objects.requireNonNull(getCommand("krecovery"), "Missing command in plugin.yml: krecovery");
            PluginCommand krole = Objects.requireNonNull(getCommand("krole"), "Missing command in plugin.yml: krole");
            saveDefaultConfig();
            // Definition files are edited on disk, so their folders and examples exist before the first command.
            DefinitionFolders.create(getDataFolder().toPath());
            jp.tyokore.kenkoku.infrastructure.item.SystemItems.load(
                    getDataFolder().toPath().resolve("items/system-items"));
            currencySettings = CurrencySettings.from(getConfig());
            var guiSettings = NpcGuiSettings.from(getConfig());
            var dialogs = new NpcDialog(this);
            if (guiSettings.type() == jp.tyokore.kenkoku.domain.npc.NpcGuiType.ORIGINAL)
                getServer().getPluginManager().registerEvents(dialogs, this);
            store = JdbcStore.open(DatabaseSettings.from(getConfig(), getDataFolder().toPath()));
            shutdown = new StorageShutdown(store, getLogger());
            tradeRecovery = new TradeRecovery(store);
            banknoteRecovery = new BanknoteRecovery(store);
            logPendingRecoveries();
            balances = new BalanceRepository(store);
            balanceService = new BalanceService(balances);
            PlayerBalanceListener balanceListener = new PlayerBalanceListener(balances, getLogger());
            getServer().getPluginManager().registerEvents(balanceListener, this);
            getServer().getOnlinePlayers().forEach(balanceListener::initialize);
            var pointRepository = new TeleportPointRepository(store);
            var teleportService = new TeleportService(balances,
                    new TeleportValidator(balances, getServer()::getWorld), getLogger());
            var ptpCommand = new PtpCommand(pointRepository, teleportService);
            ptp.setExecutor(ptpCommand);
            ptp.setTabCompleter(ptpCommand);
            var pointListService = new PointListService(new NearbyPointQuery(pointRepository), pointRepository,
                    teleportService, getServer()::getWorld);
            var ptlistCommand = new PointListCommand(pointListService);
            ptlist.setExecutor(ptlistCommand);
            ptlist.setTabCompleter(ptlistCommand);
            var pointSelection = new PointSelection(pointListService);
            var pointMerchants = new PointMerchantListener(pointSelection::select);
            getServer().getPluginManager().registerEvents(pointMerchants, this);
            var balanceCommand = new BalanceAdminCommand(balances, balanceService, currencySettings, getLogger());
            kbalance.setExecutor(balanceCommand);
            kbalance.setTabCompleter(balanceCommand);
            var krecoveryCommand = new RecoveryAdminCommand(tradeRecovery, banknoteRecovery, getLogger(), currencySettings.name());
            krecovery.setExecutor(krecoveryCommand);
            krecovery.setTabCompleter(krecoveryCommand);
            var npcDefinitions = new NpcDefinitionRepository(store);
            var npcPlacement = new NpcSpawnEggListener(npcDefinitions, new NpcSpawner());
            getServer().getPluginManager().registerEvents(npcPlacement, this);
            var npcspawnCommand = new NpcSpawnCommand(npcPlacement, npcDefinitions);
            npcspawn.setExecutor(npcspawnCommand);
            npcspawn.setTabCompleter(npcspawnCommand);
            var placementRepository = new NpcPlacementRepository(store);
            getServer().getPluginManager().registerEvents(new TeleportNpcListener(npcDefinitions,
                    guiSettings, pointListService, pointMerchants, pointSelection, dialogs, currencySettings,
                    TradeTicket::create), this);
            getServer().getPluginManager().registerEvents(new NpcPlacementListener(placementRepository, getLogger()), this);
            var itemRepository = new OriginalItemRepository(store);
            var npcReload = new NpcReloadService(npcDefinitions, itemRepository,
                    new CountryRepository(store), new DefinitionReferenceValidator(npcDefinitions));
            var npcRefresh = new NpcRefreshService(npcDefinitions, new NpcSpawner(), placementRepository,
                    new NpcRefreshLoader(getServer()::getWorld), npcReload,
                    () -> List.copyOf(getServer().getOnlinePlayers()));
            var itemFactory = new OriginalItemFactory();
            var banknoteFactory = new BanknoteFactory(currencySettings);
            var kitemCommand = new KItemCommand(
                    new OriginalItemGiveCommand(itemRepository, itemFactory), banknoteFactory, npcDefinitions);
            kitem.setExecutor(kitemCommand);
            kitem.setTabCompleter(kitemCommand);
            var tradeDispatcher = new TradeEventDispatcher(
                    new StoredTradeProcessor(npcDefinitions, itemRepository, itemFactory, new TradeService(balances)),
                    getServer().getPluginManager(), getLogger(), tradeRecovery, new TradeExecutionCounts(store));
            if (KenkokuSkriptAddon.isAvailable(getServer().getPluginManager())) {
                try {
                    TradeSkript.register(npcDefinitions, tradeDispatcher, currencySettings);
                } catch (NoClassDefFoundError | RuntimeException e) {
                    getLogger().log(Level.WARNING, "Skript trade integration is disabled", e);
                }
            }
            var merchantTrades = new MerchantTradeListener(tradeDispatcher);
            getServer().getPluginManager().registerEvents(merchantTrades, this);
            getServer().getPluginManager().registerEvents(new NpcInteractionListener(TradeTicket::create), this);
            getServer().getPluginManager().registerEvents(new TradeTicketListener(), this);
            getServer().getPluginManager().registerEvents(new NpcTradeListener(npcDefinitions, itemRepository,
                    itemFactory, merchantTrades, TradeTicket::create, currencySettings,
                    guiSettings, tradeDispatcher, dialogs, balances), this);
            var allowlist = getConfig().getStringList("items.embedded-command-allowlist");
            var kembedCommand = new EmbeddedCommandCommand(new EmbeddedCommandEditor(), allowlist);
            kembed.setExecutor(kembedCommand);
            kembed.setTabCompleter(kembedCommand);
            getLogger().info("Embedded command allowlist: "
                    + (getConfig().isSet("items.embedded-command-allowlist")
                            ? "configured" : "bundled default (key missing)")
                    + " " + allowlist + (allowlist.isEmpty() ? " (all commands denied)" : ""));
            var embeddedExecutor = new EmbeddedCommandExecutor(getServer(), getLogger(), Set.copyOf(allowlist));
            var itemTriggers = new ItemTriggerListener(acquisition -> {
                var embedded = EmbeddedCommandEditor.read(acquisition.item());
                if (embedded.isEmpty()) return false;
                int failures = embeddedExecutor.execute(acquisition.player(), embedded.get());
                if (shouldConsume(embedded.get(), failures)) acquisition.consume().run();
                return failures < embedded.get().commands().size();
            }, task -> getServer().getScheduler().runTask(this, task),
                    new AcquisitionTracker(getServer()::getCurrentTick));
            getServer().getPluginManager().registerEvents(itemTriggers, this);
            var roleSettings = RoleSettings.from(getConfig(), getDataFolder().toPath());
            var roleReader = new RoleDefinitionReader();
            roleService = new RoleService(new RoleRepository(store), Map.of(), getLogger());
            roleService.reloadFrom(roleReader.load(roleSettings.directory(), roleSettings.legacyFile()));
            var countryRepository = new CountryRepository(store);
            Runnable closePoints = () -> pointMerchants.closeViews(getServer().getOnlinePlayers());
            var ptsCommand = new PtsCommand(pointRepository, countryRepository, closePoints);
            long price = 0;
            int limit = 0;
            boolean registration = false;
            try {
                price = Long.parseLong(getConfig().getString("points.registration-price", "1000"));
                limit = Integer.parseInt(getConfig().getString("points.registration-limit", "5"));
                registration = price >= 0 && limit >= 0;
            } catch (NumberFormatException invalid) {
                // Keep management of existing points available.
            }
            if (!registration) getLogger().severe(
                    "points.registration-price または points.registration-limit が不正なため新規登録を停止しました。");
            var personal = new PlayerPointRepository(store, pointRepository, Math.max(0, price), registration ? limit : 0);
            var myPoints = new MyPointCommand(personal, closePoints);
            var myPoint = Objects.requireNonNull(getCommand("mypoint"));
            myPoint.setExecutor(myPoints);
            myPoint.setTabCompleter(myPoints);
            if (registration) getServer().getPluginManager().registerEvents(
                    new PointRegistrationMenu(personal, price, closePoints, getLogger()), this);
            pts.setExecutor(ptsCommand);
            pts.setTabCompleter(ptsCommand);
            var nationalityRepository = new NationalityRepository(store);
            var organizationRepository = new OrganizationRepository(store);
            var castes = new CasteRepository(store);
            var organizations = new OrganizationCommand(organizationRepository,
                    castes, getLogger());
            korg.setExecutor(organizations);
            korg.setTabCompleter(organizations);
            var treasuryRepository = new TreasuryRepository(store);
            var treasuryCommand = new TreasuryCommand(treasuryRepository, castes, getLogger());
            treasury.setExecutor(treasuryCommand);
            treasury.setTabCompleter(treasuryCommand);
            var countryService = new CountryService(countryRepository);
            String definitionFormat = definitionFormat(getConfig());
            var countryUpdate = new CountryUpdateCommand(npcReload, countryRepository,
                    new CountryDefinitionWriter(),
                    getDataFolder().toPath().resolve(getConfig().getString("countries.directory", "countries")),
                    definitionFormat);
            var knationalityCommand = new NationalityAdminCommand(nationalityRepository, countryRepository);
            knationality.setExecutor(knationalityCommand);
            knationality.setTabCompleter(knationalityCommand);
            var invitationService = new CountryInvitationService(new CountryInvitationRepository(store),
                    nationalityRepository, countryRepository);
            invitationService.purgeExpired(System.currentTimeMillis());
            getServer().getScheduler().runTaskTimer(this, () -> {
                try {
                    int removed = invitationService.purgeExpired(System.currentTimeMillis());
                    if (removed > 0) getLogger().info("Removed " + removed + " expired country invitations");
                } catch (SQLException e) {
                    getLogger().log(Level.WARNING, "Failed to purge expired country invitations", e);
                }
            }, 20L * 60 * 60 * 6, 20L * 60 * 60 * 6);
            boolean skriptAvailable = false;
            if (KenkokuSkriptAddon.isAvailable(getServer().getPluginManager())) {
                // Skript is optional: a failed registration must not disable the plugin.
                try {
                    KenkokuSkriptAddon.register(this, pointListService);
                    CountrySkript.register(countryRepository, nationalityRepository, invitationService, roleService);
                    ItemExpression.register(itemRepository, itemFactory);
                    getServer().getPluginManager().registerEvents(new jp.tyokore.kenkoku.presentation.command.ScriptCompletions(), this);
                    skriptAvailable = true;
                } catch (NoClassDefFoundError | RuntimeException e) {
                    getLogger().log(Level.WARNING, "Skript integration is disabled", e);
                }
            }
            var countryMenu = new jp.tyokore.kenkoku.presentation.country.CountryMenu(
                    countryRepository, nationalityRepository, invitationService, roleService, dialogs);
            var management = new CountryManagementListener(guiSettings, skriptAvailable, countryMenu);
            getServer().getPluginManager().registerEvents(management, this);
            var kupdateCommand = new KUpdateCommand(npcRefresh, npcReload,
                    getDataFolder().toPath().resolve(getConfig().getString("npc.directory", "npcs")),
                    getDataFolder().toPath().resolve(getConfig().getString("trades.directory", "trades")),
                    getDataFolder().toPath().resolve(getConfig().getString("items.directory", "items")),
                    definitionFormat, getDataFolder().toPath().resolve("items/system-items"), this::reloadRoles);
            kupdate.setExecutor(kupdateCommand);
            kupdate.setTabCompleter(kupdateCommand);
            var npcupdateCommand = new NpcUpdateCommand(npcRefresh,
                    getDataFolder().toPath().resolve(getConfig().getString("npc.directory", "npcs")),
                    getDataFolder().toPath().resolve(getConfig().getString("trades.directory", "trades")),
                    definitionFormat);
            npcupdate.setExecutor(npcupdateCommand);
            npcupdate.setTabCompleter(npcupdateCommand);
            roleApplier = new RolePermissionApplier(this, roleService, roleSettings.applyPermissions(), getLogger());
            getServer().getPluginManager().registerEvents(roleApplier, this);
            getServer().getOnlinePlayers().forEach(roleApplier::apply);
            var kcountryCommand = new CountryAdminCommand(countryRepository, countryService, countryUpdate,
                    roleService, roleApplier, management::open);
            kcountry.setExecutor(kcountryCommand);
            kcountry.setTabCompleter(kcountryCommand);
            var kroleCommand = new RoleAdminCommand(roleService, roleApplier,
                    () -> List.copyOf(getServer().getOnlinePlayers()), this::reloadRoles,
                    nationalityRepository, countryRepository);
            krole.setExecutor(kroleCommand);
            krole.setTabCompleter(kroleCommand);
            migrateIfConfigured();
            var exchange = new jp.tyokore.kenkoku.infrastructure.treasury.ExchangeRepository(
                    store, currencySettings.name(), currencySettings.unit());
            var fx = new jp.tyokore.kenkoku.presentation.currency.ExchangeCommand(
                    exchange, castes, getLogger(), currencySettings.unit(), getDataFolder().toPath());
            var kfx = Objects.requireNonNull(getCommand("kfx"));
            kfx.setExecutor(fx);
            kfx.setTabCompleter(fx);
            getServer().getPluginManager().registerEvents(fx, this);
            var accounts = balances.wallets();
            var walletMenu = new jp.tyokore.kenkoku.presentation.currency.WalletMenu(this, accounts,
                    guiSettings.type() == jp.tyokore.kenkoku.domain.npc.NpcGuiType.ORIGINAL ? dialogs : null);
            getServer().getPluginManager().registerEvents(walletMenu, this);
            var walletUse = new WalletUseListener(new WalletService(balances, banknoteFactory, banknoteRecovery, getLogger()), accounts, walletMenu);
            getServer().getPluginManager().registerEvents(walletUse, this);
            getServer().getPluginManager().registerEvents(
                    new BanknoteUseListener(new BanknoteService(balances, banknoteRecovery, getLogger()), currencySettings), this);
            var walletDisplay = new WalletBalanceDisplay();
            getServer().getScheduler().runTaskTimer(this, () -> {
                for (Player online : getServer().getOnlinePlayers()) {
                    try {
                        walletDisplay.tick(online, accounts);
                    } catch (SQLException e) {
                        getLogger().log(Level.WARNING, "Failed to read a balance", e);
                    }
                }
            }, 20L, 20L);
            var land = new TerritoryRepository(store);
            var guests = new GuestRepository(store);
            guests.clearPending();
            var guestMenu = new GuestMenu(this, guests, nationalityRepository);
            var kguest = Objects.requireNonNull(getCommand("kguest"));
            kguest.setExecutor(guestMenu);
            kguest.setTabCompleter(guestMenu);
            var manager = getServer().getPluginManager();
            manager.registerEvents(new TerritoryGuard(land, getLogger()), this);
            manager.registerEvents(guestMenu, this);
            manager.registerEvents(new CountryInvitationListener(guiSettings, skriptAvailable, countryMenu, guestMenu::reopen), this);
            String cost = getConfig().getString("territory.claim-price", "10000");
            if (cost.matches("[1-9][0-9]*") && new java.math.BigInteger(cost).bitLength() <= 63) {
                manager.registerEvents(new TerritoryMenu(this, land, Long.parseLong(cost)), this);
            } else {
                getLogger().severe("territory.claim-price が不正なため領土管理を停止しました。");
            }
            treasuryRepository.purgeExpiredHistory(System.currentTimeMillis());
            getServer().getScheduler().runTaskTimer(this, () -> {
                try {
                    treasuryRepository.purgeExpiredHistory(System.currentTimeMillis());
                } catch (SQLException e) {
                    getLogger().log(Level.WARNING, "Failed to purge expired treasury history", e);
                }
            }, 20L * 60 * 60, 20L * 60 * 60);
            getLogger().info("KenkokuPlugin enabled");
        } catch (IOException | SQLException | RuntimeException e) {
            closeStorage();
            getLogger().log(Level.SEVERE, "KenkokuPlugin initialization failed", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    /** Reloads the role definitions and reapplies permissions; shared by /krole and /kupdate. */
    private boolean reloadRoles() {
        try {
            var settings = RoleSettings.from(getConfig(), getDataFolder().toPath());
            boolean reloaded = roleService.reloadFrom(
                    new RoleDefinitionReader().load(settings.directory(), settings.legacyFile()));
            if (reloaded) roleApplier.refreshAll(List.copyOf(getServer().getOnlinePlayers()));
            return reloaded;
        } catch (SQLException e) {
            getLogger().log(Level.WARNING, "役職定義の再読込に失敗しました", e);
            return false;
        }
    }

    /**
     * Runs the one-shot migration from an old SQLite file into the current store,
     * then clears the setting. It waits for an empty server so startup writes do
     * not collide with the copy.
     */
    private void migrateIfConfigured() {
        String source = getConfig().getString("migration.source-file", "");
        if (source == null || source.isBlank()) return;
        if (!getServer().getOnlinePlayers().isEmpty()) {
            getLogger().warning("Database migration is waiting for an empty server; no player may be online.");
            return;
        }
        Path file = Path.of(source);
        if (!file.isAbsolute()) file = getDataFolder().toPath().resolve(file);
        if (!Files.isRegularFile(file)) {
            getLogger().severe("Migration source does not exist: " + file);
            return;
        }
        try {
            var settings = new DatabaseSettings(DatabaseSettings.Driver.SQLITE, "jdbc:sqlite:" + file, null, null);
            try (var sourceStore = JdbcStore.open(settings)) {
                var report = DatabaseMigrator.copy(sourceStore, store);
                getLogger().info("Database migration finished: " + report.tables() + " tables, "
                        + report.rows() + " rows");
                if (!report.skippedTables().isEmpty()) {
                    getLogger().warning("Tables missing in the target were skipped: " + report.skippedTables());
                }
            }
            getConfig().set("migration.source-file", "");
            saveConfig();
        } catch (IOException | SQLException | RuntimeException e) {
            // Do not keep running: later writes would fill the target and make a retry impossible.
            throw new IllegalStateException(
                    "Database migration failed; fix migration.source-file and restart", e);
        }
    }

    @Override
    public void onDisable() {
        jp.tyokore.kenkoku.presentation.trade.TradeContext.clear();
        jp.tyokore.kenkoku.presentation.point.TeleportContext.clear();
        if (roleApplier != null) roleApplier.detachAll();
        closeStorage();
        getLogger().info("KenkokuPlugin disabled");
    }

    /**
     * The definition file format. master-data.format is the current key; npc.format
     * is kept so existing server configs do not silently switch format.
     */
    static String definitionFormat(Configuration config) {
        return config.getString("master-data.format", config.getString("npc.format", "hocon"));
    }

    /** Removing the item is only meaningful when at least one embedded command actually ran. */
    static boolean shouldConsume(EmbeddedCommand embedded, int failures) {
        return embedded.consume() && failures < embedded.commands().size();
    }

    /** Pending entries block retries until an operator clears them with /krecovery, so surface them at startup. */
    private void logPendingRecoveries() throws SQLException {
        var trades = tradeRecovery.pending();
        var notes = banknoteRecovery.all();
        if (trades.isEmpty() && notes.isEmpty()) return;
        getLogger().info("保留中の復旧待ち: 取引 " + trades.size() + "件、紙幣 " + notes.size()
                + "件（/krecovery list で確認）");
        for (var pending : trades) {
            getLogger().info("保留（取引）: player=" + pending.player()
                    + " tradeId=" + pending.tradeId() + " reason=" + pending.reason());
        }
        for (var pending : notes) {
            getLogger().info("保留（紙幣）: player=" + pending.player()
                    + " kind=" + pending.kind() + " value=" + pending.value() + " currency=" + pending.currencyId());
        }
    }

    private void closeStorage() {
        if (shutdown != null) {
            shutdown.shutdown(java.util.List.of(
                    () -> {
                        int count = tradeRecovery.pending().size();
                        return count == 0 ? null : "取引の復旧待ち " + count + " 件";
                    },
                    () -> {
                        int count = banknoteRecovery.all().size();
                        return count == 0 ? null : "紙幣の復旧待ち " + count + " 件";
                    }));
            return;
        }
        if (store == null) return;
        try {
            store.close();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Failed to close storage", e);
        }
    }

    public BalanceRepository getBalances() { return balances; }
    public BalanceService getBalanceService() { return balanceService; }
    public CurrencySettings getCurrencySettings() { return currencySettings; }
}
