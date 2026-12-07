package jp.tyokore.kenkoku.skript;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerTeleportEvent;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser;
import ch.njol.skript.lang.util.Humanizers;
import ch.njol.util.Kleenean;

public class TeleportAddon extends ch.njol.skript.lang.DefaultEditor {

    static {
        Skript.registerExtension(new TeleportAddon());
    }
    
    // Register teleport point functions
    @SuppressWarnings("unchecked")
    public static void register() {
        // Nothing special needed here for basic registration
    }
}