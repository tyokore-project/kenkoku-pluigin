package jp.tyokore.kenkoku.presentation.country.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.ExpressionType;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Registers the Skript elements that drive the country invitation GUIs.
 * Skript is optional: these classes are only touched when it is installed.
 */
public final class CountrySkript {
    private static CountryRepository countries;
    private static NationalityRepository nationalities;
    private static CountryInvitationService invitations;
    private static RoleService roles;

    private CountrySkript() {}

    public static void register(CountryRepository countryRepository, NationalityRepository nationalityRepository,
            CountryInvitationService invitationService, RoleService roleService) {
        countries = countryRepository;
        nationalities = nationalityRepository;
        invitations = invitationService;
        roles = roleService;
        Skript.registerExpression(KingCountriesExpression.class, String.class, ExpressionType.COMBINED,
                "king countries of %player%");
        Skript.registerExpression(InvitablePlayersExpression.class, Player.class, ExpressionType.COMBINED,
                "invitable players");
        Skript.registerExpression(PendingInvitationsExpression.class, String.class, ExpressionType.COMBINED,
                "pending [country] invitations of %player%");
        Skript.registerExpression(CountryMembersExpression.class, String.class, ExpressionType.COMBINED,
                "country members of %number%");
        Skript.registerExpression(CountryInvitationsExpression.class, String.class, ExpressionType.COMBINED,
                "country invitations of %number%");
        Skript.registerExpression(PlayerHeadExpression.class, ItemStack.class, ExpressionType.COMBINED,
                "player head of %string%");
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

    static RoleService roles() {
        require();
        return roles;
    }

    private static void require() {
        if (countries == null) throw new IllegalStateException("Skript integration is not installed");
    }
}
