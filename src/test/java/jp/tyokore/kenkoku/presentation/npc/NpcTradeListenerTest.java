package jp.tyokore.kenkoku.presentation.npc;

import java.util.List;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcTradeListenerTest {
    private final CurrencySettings currency = new CurrencySettings("共通通貨", "G");

    @Test void decoratesTheDisplayWithTitleAndDescription() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        var trade = new TradeFileDefinition("石の納品", TradeFileDefinition.Type.QUEST,
                new TradeTerms(10, List.of(new ItemAmount("miner_potato", 2))), 15,
                List.of(new ItemAmount("miner_potato", 1)), null);

        NpcTradeListener.decorate(item, trade, currency);

        verify(meta).displayName(Component.text("石の納品"));
        verify(meta).lore(argThat(lore -> lore.size() == 4
                && lore.get(0).toString().contains("クエスト")
                && lore.get(1).toString().contains("10 G")
                && lore.get(1).toString().contains("miner_potato")
                && lore.get(1).toString().contains("x2")
                && lore.get(2).toString().contains("15 G")
                && lore.get(2).toString().contains("miner_potato")
                && lore.get(3).toString().contains("回数上限: 1")));
    }

    @Test void vanillaItemsUseTheirClientTranslation() {
        var material = mock(org.bukkit.Material.class);
        when(material.translationKey()).thenReturn("block.minecraft.stone");

        assertEquals(Component.translatable("block.minecraft.stone"), NpcTradeListener.itemName(material));
    }

    @Test void leavesItemsWithoutMetadataAlone() {
        ItemStack item = mock(ItemStack.class);
        var trade = new TradeFileDefinition("販売", TradeFileDefinition.Type.SELL,
                new TradeTerms(0, List.of()), 0, List.of(), null);

        assertSame(item, NpcTradeListener.decorate(item, trade, currency));
        verify(item, never()).setItemMeta(any());
    }
}
