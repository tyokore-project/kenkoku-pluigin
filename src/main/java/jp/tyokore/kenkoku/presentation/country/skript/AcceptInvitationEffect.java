package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** Accepts one pending invitation for a player. */
public final class AcceptInvitationEffect extends Effect {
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
        target.sendMessage(Component.text(accept(CountrySkript.invitations(), target, id.intValue(),
                System.currentTimeMillis())));
    }

    static String accept(CountryInvitationService invitations, Player player, int countryId, long now) {
        try {
            return switch (invitations.accept(player.getUniqueId(), countryId, now)) {
                case ACCEPTED -> "国に参加しました。";
                case NOT_FOUND -> "招待が見つかりません。";
                case EXPIRED -> "招待の期限が切れています。";
                case COUNTRY_NOT_FOUND -> "国が見つかりません。";
                case ALREADY_MEMBER -> "既に国に所属しています。";
            };
        } catch (SQLException e) {
            return "参加に失敗しました。";
        }
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "accept country invitation " + countryId + " for " + player;
    }
}
