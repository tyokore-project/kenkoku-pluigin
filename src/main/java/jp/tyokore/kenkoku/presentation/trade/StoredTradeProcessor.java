package jp.tyokore.kenkoku.presentation.trade;

import java.sql.SQLException;
import java.util.ArrayList;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Runs a stored trade for an accepted request: definition, rewards, settlement. */
public final class StoredTradeProcessor implements TradeEventDispatcher.Processor {
    static final class MissingDefinition extends IllegalStateException {
        MissingDefinition(String message) {
            super(message);
        }
    }

    private final NpcDefinitionRepository definitions;
    private final OriginalItemRepository items;
    private final OriginalItemFactory factory;
    private final TradeService trades;

    public StoredTradeProcessor(NpcDefinitionRepository definitions, OriginalItemRepository items,
            OriginalItemFactory factory, TradeService trades) {
        this.definitions = definitions;
        this.items = items;
        this.factory = factory;
        this.trades = trades;
    }

    @Override
    public Result execute(TradeRequest request) throws SQLException {
        var npc = definitions.npc(request.npcDefinitionId()).orElseThrow(
                () -> new MissingDefinition("NPC definition is missing: " + request.npcDefinitionId()));
        var offer = npc.offers().stream().filter(o -> o.tradeId() == request.tradeId()).findFirst()
                .orElseThrow(() -> new MissingDefinition("Trade is not part of the NPC: " + request.tradeId()));
        var definition = offer.definition() != null
                ? offer.definition()
                : definitions.trade(request.tradeId()).orElseThrow(
                        () -> new MissingDefinition("Trade definition is missing: " + request.tradeId()));
        var rewards = new ArrayList<ItemStack>();
        for (ItemAmount amount : definition.itemRewards()) rewards.add(item(amount));
        return definition.type() == TradeFileDefinition.Type.QUEST
                ? trades.executeQuest(request, definition.limit(), definition.costs(), definition.currencyReward(), rewards)
                : trades.execute(request.player(), definition.costs(), definition.currencyReward(), rewards);
    }

    private ItemStack item(ItemAmount amount) throws SQLException {
        Material material = Material.matchMaterial(amount.key());
        if (material != null) return new ItemStack(material, amount.amount());
        var original = items.find(amount.key()).orElseThrow(
                () -> new MissingDefinition("Unknown item identifier: " + amount.key()));
        ItemStack stack = factory.create(original);
        stack.setAmount(amount.amount());
        return stack;
    }
}
