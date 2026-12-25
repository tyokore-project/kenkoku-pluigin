package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Online players who do not belong to any country yet. */
public final class InvitablePlayersExpression extends SimpleExpression<Player> {
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        return true;
    }

    @Override
    protected Player[] get(Event event) {
        try {
            return entries(CountrySkript.nationalities(), Bukkit.getOnlinePlayers());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(InvitablePlayersExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new Player[0];
        }
    }

    static Player[] entries(NationalityRepository nationalities, Collection<? extends Player> online)
            throws SQLException {
        var rows = new ArrayList<Player>();
        for (Player player : online) {
            if (nationalities.countryOf(player.getUniqueId()).isEmpty()) rows.add(player);
        }
        return rows.toArray(Player[]::new);
    }

    @Override
    public boolean isSingle() {
        return false;
    }

    @Override
    public Class<? extends Player> getReturnType() {
        return Player.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "invitable players";
    }
}
