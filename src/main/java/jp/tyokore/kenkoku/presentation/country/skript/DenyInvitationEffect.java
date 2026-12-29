package jp.tyokore.kenkoku.presentation.country.skript;

import jp.tyokore.kenkoku.presentation.command.GameError;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Declines one pending invitation for a player. */
public final class DenyInvitationEffect extends Effect {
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
        target.sendMessage(deny(CountrySkript.invitations(), target, id.intValue()));
    }

    static String deny(CountryInvitationService invitations, Player player, int countryId) {
        try {
            return invitations.deny(player.getUniqueId(), countryId)
                    ? "招待を拒否しました。"
                    : GameError.format("招待が見つかりません。");
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(DenyInvitationEffect.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return GameError.format("拒否に失敗しました。");
        }
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "deny country invitation " + countryId + " for " + player;
    }
}
