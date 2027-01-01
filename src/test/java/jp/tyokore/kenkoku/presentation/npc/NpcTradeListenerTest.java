package jp.tyokore.kenkoku.presentation.npc;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.presentation.trade.MerchantTradeListener;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcTradeListenerTest {
    @TempDir Path directory;

    private final CurrencySettings currency = new CurrencySettings("共通通貨", "G");

    @Test void skriptRunsTheConfiguredTradeCommand() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(1, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            Player player = mock(Player.class);
            Villager npc = managed(1);
            when(npc.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
            when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
            var event = mock(PlayerInteractEntityEvent.class);
            when(event.getRightClicked()).thenReturn(npc);
            when(event.getPlayer()).thenReturn(player);
            var listener = new NpcTradeListener(repository, mock(OriginalItemRepository.class),
                    mock(OriginalItemFactory.class), mock(MerchantTradeListener.class),
                    () -> mock(ItemStack.class), currency,
                    new NpcGuiSettings(NpcGuiType.SKRIPT, "", "kenkoku-trades"),
                    mock(jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher.class), mock(NpcDialog.class),
                    mock(jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository.class));

            listener.onInteract(event);

            verify(event).setCancelled(true);
            verify(player).performCommand("kenkoku-trades");
        }
    }

    @Test void skriptWithoutACommandExplainsThatTheListIsUnavailable() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.save(new NpcFileDefinition(1, "Shop", NpcFileDefinition.Type.TRADE, null, 1, null, List.of()));
            Player player = mock(Player.class);
            Villager npc = managed(1);
            var event = mock(PlayerInteractEntityEvent.class);
            when(event.getRightClicked()).thenReturn(npc);
            when(event.getPlayer()).thenReturn(player);
            var listener = new NpcTradeListener(repository, mock(OriginalItemRepository.class),
                    mock(OriginalItemFactory.class), mock(MerchantTradeListener.class),
                    () -> mock(ItemStack.class), currency,
                    new NpcGuiSettings(NpcGuiType.SKRIPT, "", ""),
                    mock(jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher.class), mock(NpcDialog.class),
                    mock(jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository.class));

            listener.onInteract(event);

            verify(player).sendMessage(contains("利用できません"));
            verify(player, never()).performCommand(anyString());
        }
    }

    private static Villager managed(int id) {
        Villager npc = mock(Villager.class);
        Set<String> tags = new HashSet<>(Set.of(NpcSpawner.MANAGED_TAG));
        when(npc.getScoreboardTags()).thenReturn(tags);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(npc.getPersistentDataContainer()).thenReturn(data);
        when(data.get(NpcSpawner.ID_KEY, PersistentDataType.INTEGER)).thenReturn(id);
        return npc;
    }

    @Test void decoratesTheDisplayWithTitleAndDescription() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        var trade = new TradeFileDefinition("石の納品", TradeFileDefinition.Type.QUEST,
                new TradeTerms(10, List.of(new ItemAmount("miner_potato", 2))), 15,
                List.of(new ItemAmount("miner_potato", 1)), null);

        NpcTradeListener.decorate(item, trade, currency, key -> Component.text(key.equals("miner_potato") ? "鉱夫のポテト" : key));

        verify(meta).displayName(Component.text("石の納品"));
        verify(meta).lore(argThat(lore -> lore.size() == 8
                && flatten(lore.get(0)).equals("■ 種別: クエスト")
                && lore.get(0).color() == net.kyori.adventure.text.format.NamedTextColor.GRAY
                && lore.get(0).children().get(0).color() == net.kyori.adventure.text.format.NamedTextColor.AQUA
                && flatten(lore.get(1)).equals("## 支払い")
                && flatten(lore.get(2)).equals("- 10 G")
                && flatten(lore.get(3)).equals("- 鉱夫のポテト x2")
                && flatten(lore.get(4)).equals("## 受取")
                && flatten(lore.get(5)).equals("- 15 G")
                && flatten(lore.get(6)).equals("- 鉱夫のポテト x1")
                && lore.get(6).color() == net.kyori.adventure.text.format.NamedTextColor.WHITE
                && flatten(lore.get(7)).equals("■ 回数上限: 1")
                && lore.get(7).color() == net.kyori.adventure.text.format.NamedTextColor.GRAY
                && lore.get(7).children().get(0).color() == net.kyori.adventure.text.format.NamedTextColor.YELLOW));
    }

    @Test void marksEmptyTermsUnderBothHeadings() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        when(item.getItemMeta()).thenReturn(meta);
        var trade = new TradeFileDefinition("販売", TradeFileDefinition.Type.SELL,
                new TradeTerms(0, List.of()), 0, List.of(), null);
        NpcTradeListener.decorate(item, trade, currency, Component::text);
        verify(meta).lore(argThat(lore -> lore.size() == 5
                && flatten(lore.get(2)).equals("- なし") && flatten(lore.get(4)).equals("- なし")));
    }

    @Test void viewNameOverridesTheTradeTitleWhenPresent() {
        var trade = new TradeFileDefinition("石の納品", TradeFileDefinition.Type.QUEST,
                new TradeTerms(10, List.of(new ItemAmount("miner_potato", 2))), 15,
                List.of(new ItemAmount("miner_potato", 1)), null);
        ItemStack custom = mock(ItemStack.class);
        ItemMeta customMeta = mock(ItemMeta.class);
        when(custom.getItemMeta()).thenReturn(customMeta);
        when(custom.setItemMeta(customMeta)).thenReturn(true);
        NpcTradeListener.decorate(custom, trade, currency, key -> Component.text(key), "カスタム表示");
        verify(customMeta).displayName(Component.text("カスタム表示"));

        ItemStack fallback = mock(ItemStack.class);
        ItemMeta fallbackMeta = mock(ItemMeta.class);
        when(fallback.getItemMeta()).thenReturn(fallbackMeta);
        when(fallback.setItemMeta(fallbackMeta)).thenReturn(true);
        NpcTradeListener.decorate(fallback, trade, currency, key -> Component.text(key), null);
        verify(fallbackMeta).displayName(Component.text("石の納品"));
    }

    private static String flatten(Component component) {
        var text = new StringBuilder();
        if (component instanceof net.kyori.adventure.text.TextComponent plain) text.append(plain.content());
        if (component instanceof net.kyori.adventure.text.TranslatableComponent translatable) {
            text.append(translatable.key());
        }
        for (Component child : component.children()) text.append(flatten(child));
        return text.toString();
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

        assertSame(item, NpcTradeListener.decorate(item, trade, currency, Component::text));
        verify(item, never()).setItemMeta(any());
    }
}
