package jp.tyokore.kenkoku.presentation.point.skript;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkriptAddonPackagingTest {
    @Test void registersOnlyWhenSkriptIsInstalled() {
        var plugins = mock(PluginManager.class);
        when(plugins.getPlugin("Skript")).thenReturn(mock(Plugin.class));
        assertTrue(KenkokuSkriptAddon.isAvailable(plugins));

        when(plugins.getPlugin("Skript")).thenReturn(null);
        assertFalse(KenkokuSkriptAddon.isAvailable(plugins));
    }

    @Test void addonClassesAreBuiltWithThePlugin() {
        assertNotNull(KenkokuSkriptAddon.class.getResource("KenkokuSkriptAddon.class"));
        assertNotNull(PointListExpression.class.getResource("PointListExpression.class"));
        assertNotNull(TeleportPointEffect.class.getResource("TeleportPointEffect.class"));
    }
}
