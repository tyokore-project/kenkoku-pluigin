package jp.tyokore.kenkoku.presentation.npc;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.List;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.presentation.trade.MerchantTradeListener;
import jp.tyokore.kenkoku.presentation.trade.MerchantView;
import jp.tyokore.kenkoku.presentation.trade.TradeContext;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Opens the stored trade list on a trade NPC. The configured GUI type decides
 * whether it is the vanilla merchant screen, a Skript chest menu, or the
 * plugin's own dialog.
 */
public final class NpcTradeListener implements Listener {
    private static final String UNAVAILABLE = "取引一覧は現在利用できません。";

    private final NpcDefinitionRepository definitions;
    private final OriginalItemRepository items;
    private final OriginalItemFactory factory;
    private final MerchantTradeListener trades;
    private final Supplier<ItemStack> tickets;
    private final CurrencySettings currency;
    private final NpcGuiSettings settings;
    private final Consumer<TradeRequest> dispatcher;
    private final NpcDialog.Presenter dialogs;

    public NpcTradeListener(NpcDefinitionRepository definitions, OriginalItemRepository items,
            OriginalItemFactory factory, MerchantTradeListener trades, Supplier<ItemStack> tickets,
            CurrencySettings currency, NpcGuiSettings settings, Consumer<TradeRequest> dispatcher,
            NpcDialog.Presenter dialogs) {
        this.definitions = definitions;
        this.items = items;
        this.factory = factory;
        this.trades = trades;
        this.tickets = tickets;
        this.currency = currency;
        this.settings = settings;
        this.dispatcher = dispatcher;
        this.dialogs = dialogs;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager npc)) return;
        Integer id = NpcSpawner.definitionId(npc);
        if (id == null) return;
        NpcFileDefinition stored;
        try {
            stored = definitions.npc(id).orElse(null);
        } catch (SQLException e) {
            return;
        }
        if (stored == null || stored.type() != NpcFileDefinition.Type.TRADE) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        switch (settings.type()) {
            case SKRIPT -> {
                // view_name is not reflected here: the Skript chest menu does not receive offer display names.
                if (settings.tradeCommand().isBlank()) {
                    player.sendMessage("§c" + UNAVAILABLE);
                } else {
                    // Hand the NPC context over for one command; the script consumes it once.
                    TradeContext.set(player.getUniqueId(),
                            new TradeContext.Context(id, npc.getUniqueId()));
                    try {
                        player.performCommand(settings.tradeCommand());
                    } finally {
                        TradeContext.take(player.getUniqueId());
                    }
                }
                return;
            }
            case ORIGINAL -> {
                openDialog(player, npc, id, stored);
                return;
            }
            case NORMAL -> { }
        }
        List<MerchantView.Offer> offers;
        try {
            offers = offers(stored);
        } catch (SQLException e) {
            player.sendMessage("§c取引定義の取得に失敗しました。");
            return;
        }
        if (offers.isEmpty()) {
            player.sendMessage("§c表示できる取引がありません。");
            return;
        }
        trades.register(new MerchantView(npc, offers, tickets.get()));
        player.openMerchant(npc, true);
    }

    /** Original GUI: one dialog button per trade; a button runs the same settlement as the merchant screen. */
    private void openDialog(Player player, Villager npc, int npcId, NpcFileDefinition stored) {
        List<MerchantView.Offer> offers;
        try {
            offers = offers(stored);
        } catch (SQLException e) {
            player.sendMessage("§c取引定義の取得に失敗しました。");
            return;
        }
        if (offers.isEmpty()) {
            player.sendMessage("§c表示できる取引がありません。");
            return;
        }
        dialogs.show(player, Component.text(stored.name()), offers.stream().map(offer -> {
            var meta = offer.display().getItemMeta();
            Component label = meta != null && meta.displayName() != null
                    ? meta.displayName() : Component.text("取引 " + offer.tradeId());
            Component tooltip = meta != null && meta.lore() != null
                    ? Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), meta.lore())
                    : Component.empty();
            return new NpcDialog.Entry(label, tooltip, () -> {
                player.closeDialog();
                dispatcher.accept(new TradeRequest(player, npc.getUniqueId(), npcId, offer.tradeId()));
            });
        }).toList());
    }

    /** The display list of one NPC, skipping entries whose display item or trade cannot be built. */
    private List<MerchantView.Offer> offers(NpcFileDefinition npc) throws SQLException {
        var offers = new ArrayList<MerchantView.Offer>();
        int order = 0;
        for (var offer : npc.offers()) {
            var trade = offer.definition() != null
                    ? offer.definition()
                    : definitions.trade(offer.tradeId()).orElse(null);
            if (trade == null) continue;
            ItemStack item = display(offer.viewItemId());
            if (item == null) continue;
            offers.add(new MerchantView.Offer(offer.tradeId(), order++, decorate(item, trade, currency, this::itemName, offer.viewName())));
        }
        return offers;
    }

    /** Writes the trade title and a short description onto the display item. */
    static ItemStack decorate(ItemStack item, TradeFileDefinition trade, CurrencySettings currency,
            Function<String, Component> itemNames) {
        return decorate(item, trade, currency, itemNames, null);
    }

    static ItemStack decorate(ItemStack item, TradeFileDefinition trade, CurrencySettings currency,
            Function<String, Component> itemNames, String viewName) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.displayName(Component.text(viewName != null ? viewName : trade.title()));
        var lore = new ArrayList<Component>();
        lore.add(Component.text("■ 種別: ", NamedTextColor.GRAY).append(Component.text(switch (trade.type()) {
            case QUEST -> "クエスト";
            case SELL -> "販売";
            case BUY -> "買取";
        }, NamedTextColor.AQUA)));
        lore.add(Component.text("■ 支払い: ", NamedTextColor.GRAY)
                .append(terms(trade.costs().currencyCost(), trade.costs().items(), currency, itemNames).color(NamedTextColor.WHITE)));
        lore.add(Component.text("■ 受取: ", NamedTextColor.GRAY)
                .append(terms(trade.currencyReward(), trade.itemRewards(), currency, itemNames).color(NamedTextColor.WHITE)));
        if (trade.type() == TradeFileDefinition.Type.QUEST) {
            lore.add(Component.text("■ 回数上限: ", NamedTextColor.GRAY)
                    .append(Component.text(String.valueOf(trade.limit()), NamedTextColor.YELLOW)));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static Component terms(long currencyAmount, List<ItemAmount> items, CurrencySettings currency,
            Function<String, Component> itemNames) {
        var parts = new ArrayList<Component>();
        if (currencyAmount > 0) parts.add(Component.text(currency.display(currencyAmount)));
        for (ItemAmount item : items) {
            parts.add(itemNames.apply(item.key()).append(Component.text(" x" + item.amount())));
        }
        var line = Component.text("");
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) line = line.append(Component.text(", "));
            line = line.append(parts.get(i));
        }
        return parts.isEmpty() ? Component.text("なし") : line;
    }

    /**
     * A vanilla item is a translatable component, so every client shows its own language.
     * Original identifiers have no client translation and stay as written.
     */
    private Component itemName(String key) {
        Material material = Material.matchMaterial(key);
        if (material != null) return itemName(material);
        try {
            return items.find(key)
                    .<Component>map(definition -> Component.text(definition.displayName()))
                    .orElseGet(() -> Component.text(key));
        } catch (SQLException e) {
            return Component.text(key);
        }
    }

    static Component itemName(Material material) {
        return Component.translatable(material.translationKey());
    }

    private ItemStack display(String key) {
        Material material = Material.matchMaterial(key);
        if (material != null) return new ItemStack(material);
        try {
            return items.find(key).map(factory::create).orElse(null);
        } catch (SQLException e) {
            return null;
        }
    }
}
