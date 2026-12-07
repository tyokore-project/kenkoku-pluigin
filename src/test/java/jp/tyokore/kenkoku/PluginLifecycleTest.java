package jp.tyokore.kenkoku;

import java.nio.file.Path;
import java.util.logging.Logger;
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
        Server server = mock(Server.class);
        when(server.getPluginManager()).thenReturn(mock(PluginManager.class));
        doReturn(server).when(plugin).getServer();
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("ptp");
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("pts");
        return plugin;
    }

    @Test void startsWithoutBundledPointsResourceAndRegistersCommands() {
        KenkokuPlugin plugin = plugin();
        plugin.onEnable();
        assertNotNull(plugin.getPointManager());
        assertNull(plugin.getPointManager().getPoint("unknown"));
        verify(plugin, never()).saveResource(anyString(), anyBoolean());
        verify(plugin.getCommand("ptp")).setExecutor(any());
        verify(plugin.getCommand("pts")).setExecutor(any());
        verify(plugin.getServer().getPluginManager(), never()).disablePlugin(plugin);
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
}
