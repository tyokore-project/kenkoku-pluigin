package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * Countries led by a player as {@code id|name}, one string per country.
 * The GUI script splits on |.
 */
public final class KingCountriesExpression extends SimpleExpression<String> {
    private Expression<Player> player;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        player = (Expression<Player>) expressions[0];
        return true;
    }

    @Override
    protected String[] get(Event event) {
        Player target = player.getSingle(event);
        if (target == null) return new String[0];
        try {
            return entries(CountrySkript.countries(), target.getUniqueId());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(KingCountriesExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(CountryRepository countries, UUID player) throws SQLException {
        return countries.all().stream()
                .filter(country -> country.kings().contains(player))
                .map(country -> country.id() + "|" + country.name())
                .toArray(String[]::new);
    }

    @Override
    public boolean isSingle() {
        return false;
    }

    @Override
    public Class<? extends String> getReturnType() {
        return String.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "king countries of " + player;
    }
}
