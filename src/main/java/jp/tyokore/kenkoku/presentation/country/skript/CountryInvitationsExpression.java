package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;

/**
 * A country's pending invitations as {@code uuid|name|inviter|expiresAt},
 * one string per invitation. The expiry is formatted for display.
 */
public final class CountryInvitationsExpression extends SimpleExpression<String> {
    private static final DateTimeFormatter EXPIRY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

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
            return entries(CountrySkript.invitations(), id.intValue(), System.currentTimeMillis(),
                    ZoneId.systemDefault());
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(CountryInvitationsExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new String[0];
        }
    }

    static String[] entries(CountryInvitationService invitations, int countryId, long now, ZoneId zone)
            throws SQLException {
        var rows = new ArrayList<String>();
        for (CountryInvitation invitation : invitations.pendingForCountry(countryId, now)) {
            rows.add(invitation.invitee() + "|" + name(invitation.invitee()) + "|"
                    + name(invitation.inviter()) + "|"
                    + EXPIRY.withZone(zone).format(Instant.ofEpochMilli(invitation.expiresAt())));
        }
        return rows.toArray(String[]::new);
    }

    private static String name(UUID player) {
        return Optional.ofNullable(Bukkit.getOfflinePlayer(player).getName()).orElse(player.toString());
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
        return "country invitations of " + country;
    }
}
