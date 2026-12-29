package jp.tyokore.kenkoku.presentation.country.skript;

import jp.tyokore.kenkoku.presentation.command.GameError;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Accepts one pending invitation for a player. */
public final class AcceptInvitationEffect extends Effect {
    private static final Logger LOGGER = Logger.getLogger(AcceptInvitationEffect.class.getName());

    private Expression<Number> countryId;
    private Expression<Player> player;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        countryId = (Expression<Number>) expressions[0];
        player = (Expression<Player>) expressions[1];
        return true;
    }

    @Override
    protected void execute(Event event) {
        Player target = player.getSingle(event);
        Number id = countryId.getSingle(event);
        if (target == null || id == null) return;
        target.sendMessage(accept(CountrySkript.invitations(), CountrySkript.countries(),
                CountrySkript.nationalities(), target, id.intValue(), System.currentTimeMillis()));
    }

    static String accept(CountryInvitationService invitations, CountryRepository countries,
            NationalityRepository nationalities, Player player, int countryId, long now) {
        try {
            return switch (invitations.accept(player.getUniqueId(), countryId, now)) {
                case ACCEPTED -> accepted(countries, nationalities, player, countryId);
                case NOT_FOUND -> GameError.format("招待が見つかりません。");
                case EXPIRED -> GameError.format("招待の期限が切れています。");
                case COUNTRY_NOT_FOUND -> GameError.format("国が見つかりません。");
                case ALREADY_MEMBER -> GameError.format("既に国に所属しています。");
            };
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Invitation acceptance failed", e);
            return GameError.format("参加に失敗しました。");
        }
    }

    /** Announces the new member; a notification failure must not turn the accepted join into an error. */
    private static String accepted(CountryRepository countries, NationalityRepository nationalities,
            Player player, int countryId) {
        String name = "国#" + countryId;
        var recipients = new LinkedHashSet<UUID>();
        try {
            var country = countries.find(countryId);
            if (country.isPresent()) {
                name = country.get().name();
                recipients.addAll(country.get().kings());
            }
            recipients.addAll(nationalities.members(countryId));
        } catch (SQLException e) {
            // Keep the join result; only the member notification is lost.
            LOGGER.log(Level.WARNING, "Failed to notify the members of country " + countryId, e);
            return name + " に参加しました。";
        }
        recipients.remove(player.getUniqueId());
        var message = Component.text(player.getName() + " が " + name + " に参加しました。");
        for (UUID recipient : recipients) {
            Player online = Bukkit.getPlayer(recipient);
            if (online != null) online.sendMessage(message);
        }
        return name + " に参加しました。";
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "accept country invitation " + countryId + " for " + player;
    }
}
