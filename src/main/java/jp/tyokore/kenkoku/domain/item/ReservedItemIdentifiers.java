package jp.tyokore.kenkoku.domain.item;

import java.util.List;

/**
 * Identifiers that /kitem give resolves as the plugin's own items before it
 * looks at the original item definitions, so original items must not reuse them.
 */
public final class ReservedItemIdentifiers {
    public static final List<String> ALL = List.of("wallet", "banknote", "spawn_egg", "country_invitation",
            "country_management", "trade_ticket", "territory_claim", "guest_invitation", "point_register");

    private ReservedItemIdentifiers() {}
}
