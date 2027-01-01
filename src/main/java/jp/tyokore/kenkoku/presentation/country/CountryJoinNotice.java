package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class CountryJoinNotice {
    private static final Logger LOGGER = Logger.getLogger(CountryJoinNotice.class.getName());

    /** Announces the new member; a notification failure must not turn the accepted join into an error. */
    public static String accepted(CountryRepository countries, NationalityRepository nationalities,
            Player player, int countryId) {
        String name = "国名不明の国";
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

}
