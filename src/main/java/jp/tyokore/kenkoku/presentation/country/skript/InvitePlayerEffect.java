package jp.tyokore.kenkoku.presentation.country.skript;

import jp.tyokore.kenkoku.presentation.command.GameError;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.presentation.country.CountryAdminCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Invites a player to a country; only that country's king or an admin may do it. */
public final class InvitePlayerEffect extends Effect {
    private Expression<Player> invitee;
    private Expression<Number> countryId;
    private Expression<Player> inviter;

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        invitee = (Expression<Player>) expressions[0];
        countryId = (Expression<Number>) expressions[1];
        inviter = (Expression<Player>) expressions[2];
        return true;
    }

    @Override
    protected void execute(Event event) {
        Player target = invitee.getSingle(event);
        Number id = countryId.getSingle(event);
        Player by = inviter.getSingle(event);
        if (target == null || id == null || by == null) return;
        by.sendMessage(invite(CountrySkript.countries(), CountrySkript.invitations(),
                target, id.intValue(), by, System.currentTimeMillis()));
    }

    static String invite(CountryRepository countries, CountryInvitationService invitations,
            Player invitee, int countryId, Player inviter, long now) {
        try {
            var country = countries.find(countryId);
            if (country.isEmpty()) return GameError.format("国が見つかりません。");
            if (!country.get().kings().contains(inviter.getUniqueId())
                    && !inviter.hasPermission(CountryAdminCommand.PERMISSION)) {
                return GameError.format("この国の国王ではありません。");
            }
            return switch (invitations.invite(countryId, invitee.getUniqueId(), inviter.getUniqueId(), now)) {
                case INVITED -> {
                    // The invitee is online (the candidate list is online players), so show the approval GUI.
                    invitee.performCommand("kenkoku-country approvals");
                    yield invitee.getName() + " を招待しました。";
                }
                case COUNTRY_NOT_FOUND -> GameError.format("国が見つかりません。");
                case ALREADY_MEMBER -> GameError.format(invitee.getName() + " は既に国に所属しています。");
            };
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(InvitePlayerEffect.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return GameError.format("招待の保存に失敗しました。");
        }
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "invite " + invitee + " to country " + countryId + " by " + inviter;
    }
}
