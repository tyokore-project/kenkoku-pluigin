package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Optional;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/**
 * A player's pending invitations as {@code countryId|countryName|inviter|expiresAt}.
 * The approval GUI splits on |.
 */
public final class PendingInvitationsExpression extends SimpleExpression<String> {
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
            return entries(CountrySkript.invitations(), CountrySkript.countries(), target,
                    System.currentTimeMillis());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(PendingInvitationsExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(CountryInvitationService invitations, CountryRepository countries, Player player,
            long now) throws SQLException {
        var rows = new ArrayList<String>();
        for (var invitation : invitations.pending(player.getUniqueId(), now)) {
            String name = countries.findAny(invitation.countryId())
                    .map(CountryRepository.Country::name).orElse("?");
            String inviter = Optional.ofNullable(Bukkit.getOfflinePlayer(invitation.inviter()).getName())
                    .orElse(invitation.inviter().toString());
            rows.add(invitation.countryId() + "|" + name + "|" + inviter + "|" + invitation.expiresAt());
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
        return "pending invitations of " + player;
    }
}
