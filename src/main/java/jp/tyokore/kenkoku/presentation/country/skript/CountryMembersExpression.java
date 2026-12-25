package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.UUID;
import java.util.Comparator;
import java.math.BigInteger;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.Event;

/**
 * A country's members as {@code uuid|name|online|role name|...}, one string per member.
 * The GUI splits on | and shows each line as a player head.
 */
public final class CountryMembersExpression extends SimpleExpression<String> {
    // Numeric IDs precede textual IDs. Never parse long numeric IDs into a fixed-width integer.
    private static final Comparator<String> ROLE_ORDER = Comparator
            .comparing((String id) -> id.matches("[0-9]+") ? new BigInteger(id) : BigInteger.valueOf(-1))
            .thenComparing(Comparator.naturalOrder()).reversed();

    private Expression<Number> country;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        country = (Expression<Number>) expressions[0];
        return true;
    }

    @Override
    protected String[] get(Event event) {
        Number id = country.getSingle(event);
        if (id == null) return new String[0];
        try {
            return entries(CountrySkript.nationalities(), CountrySkript.roles(), id.intValue());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(CountryMembersExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(NationalityRepository nationalities, RoleService roles, int countryId)
            throws SQLException {
        var rows = new ArrayList<String>();
        for (UUID member : nationalities.members(countryId)) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(member);
            String name = player.getName() != null ? player.getName() : member.toString();
            var names = roles.rolesOf(member).stream().sorted(ROLE_ORDER)
                    .map(id -> roles.find(id).map(role -> role.name()).orElse(id).replace('|', '｜'))
                    .toList();
            rows.add(member + "|" + name + "|" + player.isOnline() + "|"
                    + (names.isEmpty() ? "なし" : String.join("|", names)));
        }
        return rows.toArray(String[]::new);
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
        return "country members of " + country;
    }
}
