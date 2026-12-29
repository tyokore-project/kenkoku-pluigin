package jp.tyokore.kenkoku.presentation.point.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.ExpressionType;
import jp.tyokore.kenkoku.application.point.PointListService;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Registers the Skript elements of the nearby point list and the shared
 * teleport path. Skript is optional: without it nothing is registered and the
 * plugin keeps working.
 */
public final class KenkokuSkriptAddon {
    public static final String PLUGIN_NAME = "Skript";

    private static PointListService pointList;

    private KenkokuSkriptAddon() {}

    public static boolean isAvailable(PluginManager plugins) {
        return plugins.getPlugin(PLUGIN_NAME) != null;
    }

    public static void register(JavaPlugin plugin, PointListService service) {
        pointList = service;
        Skript.registerAddon(plugin);
        Skript.registerExpression(PointListExpression.class, String.class, ExpressionType.COMBINED,
                "nearby point entries (of|for) %player% within %number% [block[s]]");
        Skript.registerExpression(TeleportContextExpression.class, String.class, ExpressionType.COMBINED,
                "teleport context of %player%");
        Skript.registerEffect(TeleportPointEffect.class, "teleport %player% to point %number%");
    }

    static PointListService service() {
        if (pointList == null) throw new IllegalStateException("Skript integration is not installed");
        return pointList;
    }
}
