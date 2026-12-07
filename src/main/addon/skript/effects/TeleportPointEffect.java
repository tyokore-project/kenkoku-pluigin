package jp.tyokore.kenkoku.skript.effects;

import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expr;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import org.bukkit.Location;
import org.bukkit.event.Event;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointManager;

public class TeleportPointEffect extends Effect {
    
    private Expr<String> pointName;
    private Expr<Number> xExpr;
    private Expr<Number> yExpr;
    private Expr<Number> zExpr;
    private Expr<String> worldExpr;
    
    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expr<?>[] exprs, int matchedPattern, Kleenean normalized, java.util.List<?> parametri) {
        pointName = (Expr<String>) exprs[0];
        xExpr = (Expr<Number>) exprs[1];
        yExpr = (Expr<Number>) exprs[2];
        zExpr = (Expr<Number>) exprs[3];
        worldExpr = (Expr<String>) exprs[4];
        return true;
    }
    
    @Override
    public String toString(boolean debug) {
        return "teleport to point %pointName% at %x%, %y%, %z% in %world%";
    }
    
    @Override
    @SuppressWarnings("unchecked")
    public void run(Event e) {
        String name = pointName.getSingle(e);
        double x = xExpr.getSingle(e).doubleValue();
        double y = yExpr.getSingle(e).doubleValue();
        double z = zExpr.getSingle(e).doubleValue();
        String world = worldExpr.getSingle(e);
        
        Location loc = new Location(Bukkit.getWorld(world), x, y, z);
        
        if (loc.getWorld() != null) {
            // Get the player who triggered this (would need context)
            // For now, just log
            // In actual usage, this would be called from player context
            getLogger().info("Teleporting to: " + loc);
        }
    }
}