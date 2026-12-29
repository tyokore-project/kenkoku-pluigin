package jp.tyokore.kenkoku.application.npc;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;

/**
 * Checks one NPC definition against the registered trades before it is stored.
 * Item existence cannot be checked yet because no item registry is stored;
 * item keys are format-validated by TradeTerms.
 */
public final class DefinitionReferenceValidator {
    private final NpcDefinitionRepository trades;

    public DefinitionReferenceValidator(NpcDefinitionRepository trades) {
        this.trades = Objects.requireNonNull(trades);
    }

    /** Returns one message per unresolved or conflicting trade reference; empty means valid. */
    public List<String> validate(NpcFileDefinition npc) throws SQLException {
        Objects.requireNonNull(npc);
        var problems = new ArrayList<String>();
        for (Offer offer : npc.offers()) {
            var stored = trades.trade(offer.tradeId()).orElse(null);
            String where = "NPC " + npc.name() + ", slot " + offer.slot() + ": trade " + offer.tradeId();
            if (stored == null) {
                if (offer.definition() == null) problems.add(where + " is not registered");
            } else if (offer.definition() != null && !stored.equals(offer.definition())) {
                problems.add(where + " is already registered with different contents");
            }
        }
        return problems;
    }
}
