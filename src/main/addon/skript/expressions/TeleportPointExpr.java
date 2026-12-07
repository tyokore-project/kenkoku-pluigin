package jp.tyokore.kenkoku.skript.expressions;

import ch.njol.skript.lang.Expr;
import ch.njol.skript.lang.util.Vector;
import ch.njol.util.Kleenean;
import org.bukkit.Location;
import org.bukkit.World;

import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointManager;

import org.bukkit.plugin.java.JavaPlugin;

public class TeleportPointExpr extends Expr<TeleportPoint> {

    private Expr<String> nameExpr;
    private TeleportPointManager manager;
    
    @Override
    public boolean isSingle() {
        return true;
    }

    @SuppressWarnings("unchecked")
    @Override
    public int init(Expression<?>[] args, Kleenean matched, JavaPlugin plugin) {
        manager = (TeleportPointManager) plugin;
        nameExpr = (Expr<String>) args[0];
        return 0;
    }

    @Override
    public String toString(Event e, boolean debug) {
        return "teleport point %nameExpr%";
    }
    
    @Override
    public boolean remove(Event e) {
        return false;
    }
    
    @SuppressWarnings("unchecked")
    @Override
    public Class<? extends TeleportPoint> getReturnType() {
        return TeleportPoint.class;
    }
    
    @Override
    @SuppressWarnings("rawtypes")
    public void prepareCustom(Event e, java.util.List<Object> ls) {
        // Get the point name from Skript
        String name = (String) nameExpr.getSingle(e);
        if (name != null) {
            TeleportPoint point = manager.getPoint(name);
            if (point != null) {
                ls.add(point);
            }
        }
    }
}