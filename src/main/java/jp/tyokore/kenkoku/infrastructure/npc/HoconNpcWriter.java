package jp.tyokore.kenkoku.infrastructure.npc;

import com.typesafe.config.ConfigRenderOptions;
import com.typesafe.config.ConfigValueFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;

/** Renders one NPC definition as HOCON that {@link NpcDefinitionReader} reads back unchanged. */
public final class HoconNpcWriter {
    public String write(NpcFileDefinition npc) {
        return ConfigValueFactory.fromMap(root(npc)).render(ConfigRenderOptions.defaults().setOriginComments(false));
    }

    static Map<String, Object> root(NpcFileDefinition npc) {
        var root = new LinkedHashMap<String, Object>();
        root.put("id", npc.id());
        root.put("name", npc.name());
        root.put("type", npc.type().name().toLowerCase(Locale.ROOT));
        if (npc.skin() != null) root.put("skin", npc.skin());
        root.put("level", npc.level());
        if (npc.profession() != null) root.put("profession", npc.profession());
        if (!NpcFileDefinition.Option.EMPTY.equals(npc.option())) {
            var option = new LinkedHashMap<String, Object>();
            if (npc.option().pointRadius() != null) option.put("point_radius", npc.option().pointRadius());
            if (npc.option().distancePricing() != null) {
                option.put("distance_pricing", npc.option().distancePricing());
            }
            if (npc.option().baseFee() != null) option.put("base_fee", npc.option().baseFee());
            if (npc.option().perBlock() != null) option.put("per_block", npc.option().perBlock());
            if (npc.option().rankStep() != null) option.put("rank_step", npc.option().rankStep());
            root.put("option", option);
        }
        root.put("trades", npc.offers().stream().map(HoconNpcWriter::offer).toList());
        return root;
    }

    private static Map<String, Object> offer(Offer offer) {
        var row = new LinkedHashMap<String, Object>();
        row.put("id", offer.tradeId());
        row.put("slot", offer.slot());
        row.put("view_item_id", offer.viewItemId());
        if (offer.viewName() != null) row.put("view_name", offer.viewName());
        if (offer.definition() == null) return row;
        TradeFileDefinition trade = offer.definition();
        row.put("title", trade.title());
        row.put("type", trade.type().name().toLowerCase(Locale.ROOT));
        row.put("costs", terms(trade.costs().currencyCost(), trade.costs().items()));
        row.put("rewards", terms(trade.currencyReward(), trade.itemRewards()));
        if (trade.limit() != null) row.put("limit", trade.limit());
        return row;
    }

    private static Map<String, Object> terms(long currency, List<ItemAmount> items) {
        var terms = new LinkedHashMap<String, Object>();
        terms.put("currency", currency);
        terms.put("items", items.stream().map(item -> Map.of("id", item.key(), "amount", item.amount())).toList());
        return terms;
    }
}
