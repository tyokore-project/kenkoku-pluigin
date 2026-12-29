package jp.tyokore.kenkoku;

import java.nio.file.Path;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PluginLifecycleTest {
    @TempDir Path directory;

    private KenkokuPlugin plugin() {
        KenkokuPlugin plugin = mock(KenkokuPlugin.class, CALLS_REAL_METHODS);
        doReturn(directory.resolve("data").toFile()).when(plugin).getDataFolder();
        doReturn(mock(Logger.class)).when(plugin).getLogger();
        doNothing().when(plugin).saveDefaultConfig();
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        config.set("currency.name", "共通通貨");
        config.set("currency.unit", "coin");
        doReturn(config).when(plugin).getConfig();
        Server server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
        when(server.getScheduler()).thenReturn(mock(org.bukkit.scheduler.BukkitScheduler.class));
        doReturn(server).when(plugin).getServer();
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("ptp");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("pts");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("mypoint");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kfx");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kbalance");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("npcspawn");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("npcupdate");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kupdate");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kitem");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kembed");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kguest");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("kcountry");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("korg");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("treasury");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("knationality");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("ptlist");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("krecovery");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("krole");
        return plugin;
    }

    @Test void startsWithoutBundledPointsResourceAndRegistersCommands() {
        KenkokuPlugin plugin = plugin();
        plugin.onEnable();
        assertTrue(java.nio.file.Files.isDirectory(directory.resolve("data").resolve("npcs")));
        verify(plugin, never()).saveResource(anyString(), anyBoolean());
        verify(plugin.getCommand("ptp")).setExecutor(any());
        verify(plugin.getCommand("pts")).setExecutor(any());
        verify(plugin.getCommand("kbalance")).setExecutor(any(jp.tyokore.kenkoku.presentation.currency.BalanceAdminCommand.class));
        verify(plugin.getCommand("krecovery")).setExecutor(any(jp.tyokore.kenkoku.presentation.recovery.RecoveryAdminCommand.class));
        verify(plugin.getCommand("npcspawn")).setExecutor(any(jp.tyokore.kenkoku.presentation.npc.NpcSpawnCommand.class));
        verify(plugin.getCommand("krole")).setExecutor(any(jp.tyokore.kenkoku.presentation.role.RoleAdminCommand.class));
        verify(plugin.getServer().getPluginManager()).registerEvents(any(jp.tyokore.kenkoku.presentation.role.RolePermissionApplier.class), eq(plugin));
        for (String name : java.util.List.of("ptp", "pts", "mypoint", "kfx", "kbalance", "npcspawn", "npcupdate", "kupdate",
                "kitem", "kembed", "kcountry", "korg", "treasury", "knationality", "ptlist",
                "krecovery", "krole")) {
            verify(plugin.getCommand(name)).setTabCompleter(any(org.bukkit.command.TabCompleter.class));
        }
        verify(plugin.getServer().getPluginManager()).registerEvents(any(jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener.class), eq(plugin));
        verify(plugin.getServer().getPluginManager(), never()).disablePlugin(plugin);
        plugin.onDisable();
    }

    @Test void invalidPointLimitOnlyDisablesRegistration() {
        var plugin = plugin();
        plugin.getConfig().set("points.registration-limit", "invalid");
        plugin.onEnable();
        verify(plugin.getServer().getPluginManager(), never()).disablePlugin(plugin);
        verify(plugin.getCommand("mypoint")).setExecutor(any());
        verify(plugin.getCommand("kfx")).setExecutor(any());
        verify(plugin.getServer().getPluginManager(), never()).registerEvents(
                any(jp.tyokore.kenkoku.presentation.point.PointRegistrationMenu.class), eq(plugin));
        plugin.onDisable();
    }

    @Test void initializesOnlinePlayersAndClosesStorage() throws Exception {
        KenkokuPlugin plugin = plugin();
        var player = mock(org.bukkit.entity.Player.class);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        Server server = plugin.getServer();
        doReturn(java.util.List.of(player)).when(server).getOnlinePlayers();
        plugin.onEnable();
        assertEquals("coin", plugin.getCurrencySettings().unit());
        assertEquals(0, plugin.getBalances().get(player.getUniqueId()));
        assertTrue(plugin.getBalanceService().deposit(player.getUniqueId(), 17));
        verify(plugin.getServer().getPluginManager()).registerEvents(any(jp.tyokore.kenkoku.presentation.currency.PlayerBalanceListener.class), eq(plugin));
        var balances = plugin.getBalances();
        plugin.onDisable();
        plugin.onDisable();
        assertThrows(java.sql.SQLException.class, () -> balances.get(player.getUniqueId()));
        try (var reopened = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("data"))) {
            assertEquals(17, new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(reopened).get(player.getUniqueId()));
        }
    }

    @Test void disablesWhenDataDirectoryCannotBeCreated() throws Exception {
        KenkokuPlugin plugin = plugin();
        java.nio.file.Files.createFile(directory.resolve("data"));
        assertDoesNotThrow(plugin::onEnable);
        verify(plugin.getServer().getPluginManager()).disablePlugin(plugin);
        verify(plugin.getLogger()).log(eq(java.util.logging.Level.SEVERE), anyString(), any(Throwable.class));
    }

    @Test void disablesWhenCommandDefinitionIsMissing() {
        KenkokuPlugin plugin = plugin();
        doReturn(null).when(plugin).getCommand("pts");
        assertDoesNotThrow(plugin::onEnable);
        verify(plugin.getServer().getPluginManager()).disablePlugin(plugin);
        verify(plugin.getLogger()).log(eq(java.util.logging.Level.SEVERE), anyString(), any(Throwable.class));
        verify(plugin.getCommand("ptp"), never()).setExecutor(any());
    }

    @Test void consumesOnlyWhenAtLeastOneEmbeddedCommandRan() {
        var embedded = new EmbeddedCommand(Trigger.ACQUIRE, true, java.util.List.of("say a", "say b"));

        assertTrue(KenkokuPlugin.shouldConsume(embedded, 0));
        assertTrue(KenkokuPlugin.shouldConsume(embedded, 1));
        assertFalse(KenkokuPlugin.shouldConsume(embedded, 2));
        assertFalse(KenkokuPlugin.shouldConsume(
                new EmbeddedCommand(Trigger.ACQUIRE, false, java.util.List.of("say a")), 0));
    }

    @Test void successfulEmbeddedCommandUseSwingsAndCancels() {
        KenkokuPlugin plugin = plugin();
        plugin.getConfig().set("items.embedded-command-allowlist", java.util.List.of("say"));
        var console = mock(org.bukkit.command.ConsoleCommandSender.class);
        var server = plugin.getServer();
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), eq("say hi"))).thenReturn(true);
        plugin.onEnable();
        var player = embeddedPlayer();
        var event = useEvent(player, embeddedUse(), org.bukkit.inventory.EquipmentSlot.HAND);

        itemTriggerListener(plugin).onUse(event);

        verify(player).swingMainHand();
        verify(player, never()).swingOffHand();
        verify(event).setCancelled(true);
    }

    @Test void allowlistDeniedEmbeddedCommandUseDoesNotSwingButCancels() {
        KenkokuPlugin plugin = plugin();
        plugin.getConfig().set("items.embedded-command-allowlist", java.util.List.of());
        var server = plugin.getServer();
        when(server.getConsoleSender()).thenReturn(mock(org.bukkit.command.ConsoleCommandSender.class));
        when(server.dispatchCommand(any(), anyString())).thenReturn(true);
        plugin.onEnable();
        var player = embeddedPlayer();
        var event = useEvent(player, embeddedUse(), org.bukkit.inventory.EquipmentSlot.OFF_HAND);

        itemTriggerListener(plugin).onUse(event);

        verify(player, never()).swingMainHand();
        verify(player, never()).swingOffHand();
        verify(event).setCancelled(true);
        verify(server, never()).dispatchCommand(any(), anyString());
    }

    @Test void failedEmbeddedCommandUseDoesNotSwingButCancels() {
        KenkokuPlugin plugin = plugin();
        plugin.getConfig().set("items.embedded-command-allowlist", java.util.List.of("say"));
        var console = mock(org.bukkit.command.ConsoleCommandSender.class);
        var server = plugin.getServer();
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), eq("say hi"))).thenReturn(false);
        plugin.onEnable();
        var player = embeddedPlayer();
        var event = useEvent(player, embeddedUse(), org.bukkit.inventory.EquipmentSlot.HAND);

        itemTriggerListener(plugin).onUse(event);

        verify(player, never()).swingMainHand();
        verify(player, never()).swingOffHand();
        verify(event).setCancelled(true);
    }

    private jp.tyokore.kenkoku.presentation.item.ItemTriggerListener itemTriggerListener(KenkokuPlugin plugin) {
        var captor = org.mockito.ArgumentCaptor.forClass(org.bukkit.event.Listener.class);
        verify(plugin.getServer().getPluginManager(), atLeastOnce()).registerEvents(captor.capture(), eq(plugin));
        return captor.getAllValues().stream()
                .filter(jp.tyokore.kenkoku.presentation.item.ItemTriggerListener.class::isInstance)
                .map(jp.tyokore.kenkoku.presentation.item.ItemTriggerListener.class::cast)
                .findFirst().orElseThrow();
    }

    private org.bukkit.entity.Player embeddedPlayer() {
        var player = mock(org.bukkit.entity.Player.class);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(player.getName()).thenReturn("Alice");
        return player;
    }

    private org.bukkit.inventory.ItemStack embeddedUse() {
        var item = mock(org.bukkit.inventory.ItemStack.class);
        var meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
        var data = mock(org.bukkit.persistence.PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.TRIGGER_KEY,
                org.bukkit.persistence.PersistentDataType.STRING)).thenReturn("USE");
        when(data.get(jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.COMMANDS_KEY,
                org.bukkit.persistence.PersistentDataType.STRING)).thenReturn("say hi");
        return item;
    }

    @Test void migratesTheConfiguredSourceAndClearsTheSetting() throws Exception {
        try (var source = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("source"))) {
            new jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository(source).save(
                    new jp.tyokore.kenkoku.domain.npc.NpcFileDefinition(42, "移行NPC",
                            jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Type.TRADE, null, 1, null,
                            java.util.List.of()));
        }
        KenkokuPlugin plugin = plugin();
        doNothing().when(plugin).saveConfig();
        plugin.getConfig().set("migration.source-file",
                directory.resolve("source").resolve("kenkoku.db").toString());

        plugin.onEnable();

        assertEquals("", plugin.getConfig().getString("migration.source-file"));
        plugin.onDisable();
        try (var target = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("data"))) {
            assertTrue(new jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository(target).npc(42).isPresent());
        }
    }

    @Test void doesNotMigrateWhileAPlayerIsOnline() throws Exception {
        try (var source = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("source"))) {
            new jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository(source).save(
                    new jp.tyokore.kenkoku.domain.npc.NpcFileDefinition(42, "移行NPC",
                            jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Type.TRADE, null, 1, null,
                            java.util.List.of()));
        }
        KenkokuPlugin plugin = plugin();
        var online = mock(org.bukkit.entity.Player.class);
        when(online.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(online.getName()).thenReturn("Alice");
        var server = plugin.getServer();
        doReturn(java.util.List.of(online)).when(server).getOnlinePlayers();
        String source = directory.resolve("source").resolve("kenkoku.db").toString();
        plugin.getConfig().set("migration.source-file", source);

        plugin.onEnable();

        assertEquals(source, plugin.getConfig().getString("migration.source-file"));
        plugin.onDisable();
        try (var target = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("data"))) {
            assertTrue(new jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository(target).npc(42).isEmpty());
        }
    }

    private org.bukkit.event.player.PlayerInteractEvent useEvent(org.bukkit.entity.Player player,
            org.bukkit.inventory.ItemStack item, org.bukkit.inventory.EquipmentSlot hand) {
        var event = mock(org.bukkit.event.player.PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(org.bukkit.event.block.Action.RIGHT_CLICK_AIR);
        when(event.getPlayer()).thenReturn(player);
        when(event.getItem()).thenReturn(item);
        when(event.getHand()).thenReturn(hand);
        return event;
    }

    @Test void releasesRoleAttachmentsOnDisable() throws Exception {
        var data = directory.resolve("data");
        java.nio.file.Files.createDirectories(data.resolve("roles"));
        java.nio.file.Files.writeString(data.resolve("roles").resolve("king.conf"), """
            id = "king"
            name = "国王"
            permissions = ["kenkoku.role.king"]
            """);
        var playerId = java.util.UUID.randomUUID();
        try (var store = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(data)) {
            new jp.tyokore.kenkoku.infrastructure.role.RoleRepository(store).assign(playerId, "king");
        }
        var player = mock(org.bukkit.entity.Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getName()).thenReturn("Alice");
        var attachment = mock(org.bukkit.permissions.PermissionAttachment.class);
        when(player.addAttachment(any())).thenReturn(attachment);
        KenkokuPlugin plugin = plugin();
        var server = plugin.getServer();
        doReturn(java.util.List.of(player)).when(server).getOnlinePlayers();
        plugin.onEnable();
        verify(player).addAttachment(plugin);
        plugin.onDisable();
        verify(player).removeAttachment(attachment);
        plugin.onDisable();
        verify(player, times(1)).removeAttachment(any());
    }

    @Test void logsEffectiveAllowlistFromBundledDefaultsWhenKeyIsMissing() {
        KenkokuPlugin plugin = plugin();
        var defaults = new org.bukkit.configuration.file.YamlConfiguration();
        defaults.set("items.embedded-command-allowlist", java.util.List.of("give", "say"));
        plugin.getConfig().setDefaults(defaults);

        plugin.onEnable();

        verify(plugin.getLogger()).info(argThat((String message) -> message.contains("Embedded command allowlist")
                && message.contains("bundled default") && message.contains("give") && message.contains("say")));
    }

    @Test void logsExplicitEmptyAllowlistAsAllDenied() {
        KenkokuPlugin plugin = plugin();
        plugin.getConfig().set("items.embedded-command-allowlist", java.util.List.of());

        plugin.onEnable();

        verify(plugin.getLogger()).info(argThat((String message) -> message.contains("Embedded command allowlist")
                && message.contains("configured") && message.contains("all commands denied")));
    }

    @Test void logsPendingRecoveriesFoundAtStartup() throws Exception {
        var player = java.util.UUID.randomUUID();
        try (var store = jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.open(directory.resolve("data"))) {
            new jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery(store).markPending(player, 7, "PROCESSING");
            new jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery(store)
                    .begin(player, jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Kind.DEPOSIT, 100);
        }
        KenkokuPlugin plugin = plugin();
        plugin.onEnable();

        verify(plugin.getLogger()).info(argThat((String message) -> message.contains("保留中の復旧待ち")
                && message.contains("取引 1件") && message.contains("紙幣 1件")));
        verify(plugin.getLogger()).info(argThat((String message) -> message.contains("保留（取引）")
                && message.contains(player.toString()) && message.contains("PROCESSING")));
        verify(plugin.getLogger()).info(argThat((String message) -> message.contains("保留（紙幣）")
                && message.contains("DEPOSIT") && message.contains("100")));
        plugin.onDisable();
    }

    @Test void readsDefinitionFormatFromMasterDataFallingBackToNpcFormat() {
        var config = new org.bukkit.configuration.file.YamlConfiguration();
        assertEquals("hocon", KenkokuPlugin.definitionFormat(config));
        config.set("npc.format", "json");
        assertEquals("json", KenkokuPlugin.definitionFormat(config));
        config.set("master-data.format", "yaml");
        assertEquals("yaml", KenkokuPlugin.definitionFormat(config));
    }
}
