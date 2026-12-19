package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.ExpressionType;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.entity.Player;

/**
 * Registers the Skript elements that drive the country invitation GUIs.
 * Skript is optional: these classes are only touched when it is installed.
 */
public final class CountrySkript {
    private static CountryRepository countries;
    private static NationalityRepository nationalities;
    private static CountryInvitationService invitations;

    private CountrySkript() {}

    public static void register(CountryRepository countryRepository, NationalityRepository nationalityRepository,
            CountryInvitationService invitationService) {
        countries = countryRepository;
        nationalities = nationalityRepository;
        invitations = invitationService;
        Skript.registerExpression(KingCountriesExpression.class, String.class, ExpressionType.SIMPLE,
                "king countries of %player%");
        Skript.registerExpression(InvitablePlayersExpression.class, Player.class, ExpressionType.SIMPLE,
                "invitable players");
        Skript.registerExpression(PendingInvitationsExpression.class, String.class, ExpressionType.SIMPLE,
                "pending [country] invitations of %player%");
        Skript.registerEffect(InvitePlayerEffect.class,
                "[kenkoku] invite %player% to country %number% by %player%");
        Skript.registerEffect(AcceptInvitationEffect.class,
                "[kenkoku] accept [country] invitation [from] %number% for %player%");
        Skript.registerEffect(DenyInvitationEffect.class,
                "[kenkoku] deny [country] invitation [from] %number% for %player%");
    }

    static CountryRepository countries() {
        require();
        return countries;
    }

    static NationalityRepository nationalities() {
        require();
        return nationalities;
    }

    static CountryInvitationService invitations() {
        require();
        return invitations;
    }

    private static void require() {
        if (countries == null) throw new IllegalStateException("Skript integration is not installed");
    }
}
