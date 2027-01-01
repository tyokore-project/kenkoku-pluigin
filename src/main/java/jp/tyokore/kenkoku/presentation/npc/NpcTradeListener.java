package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import jp.tyokore.kenkoku.application.trade.TradeBatch;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.presentation.trade.TradeEventDispatcher;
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
    private final TradeEventDispatcher dispatcher;
    private final NpcDialog dialogs;
    private final BalanceRepository balances;

    public NpcTradeListener(NpcDefinitionRepository definitions, OriginalItemRepository items,
            OriginalItemFactory factory, MerchantTradeListener trades, Supplier<ItemStack> tickets,
            CurrencySettings currency, NpcGuiSettings settings, TradeEventDispatcher dispatcher,
            NpcDialog dialogs, BalanceRepository balances) {
        this.balances = balances;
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
            stored = definitions.npcForDisplay(id).orElse(null);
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
                    player.sendMessage(GameError.format(UNAVAILABLE));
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
                openDialog(player, npc, stored);
                return;
            }
            case NORMAL -> { }
        }
        List<MerchantView.Offer> offers;
        try {
            offers = offers(stored);
        } catch (SQLException e) {
            player.sendMessage(GameError.format("取引定義の取得に失敗しました。"));
            return;
        }
        if (offers.isEmpty()) {
            player.sendMessage("§e表示できる取引がありません。");
            return;
        }
        trades.register(new MerchantView(npc, offers, tickets.get()));
        player.openMerchant(npc, true);
    }

    private record Product(MerchantView.Offer offer, TradeFileDefinition trade) {
        Component name() { return offer.display().getItemMeta().displayName(); }
        Component terms() {
            var lore = offer.display().getItemMeta().lore();
            return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lore.subList(1, lore.size()));
        }
    }

    private record View(TradeFileDefinition.Type type, int page, Product selected, int quantity) {}

    private void openDialog(Player player, Villager npc, NpcFileDefinition stored) {
        try {
            var products = new ArrayList<Product>();
            var definitionsById = new java.util.HashMap<Integer, TradeFileDefinition>();
            for (var entry : stored.offers()) definitionsById.put(entry.tradeId(), entry.definition());
            for (var offer : offers(stored)) {
                products.add(new Product(offer, definitionsById.get(offer.tradeId())));
            }
            if (products.isEmpty()) {
                player.sendMessage("§e表示できる取引がありません。");
                return;
            }
            new Shop(player, npc, stored, products).show(new View(products.getFirst().trade().type(), 0, null, 1), "");
        } catch (SQLException e) {
            player.sendMessage(GameError.format("取引定義の取得に失敗しました。"));
        }
    }

    private final class Shop {
        final Player player;
        final Villager npc;
        final NpcFileDefinition stored;
        final List<Product> products;

        Shop(Player player, Villager npc, NpcFileDefinition stored, List<Product> products) {
            this.player = player;
            this.npc = npc;
            this.stored = stored;
            this.products = products;
        }

        void show(View view, String result) {
            var group = products.stream().filter(p -> p.trade().type() == view.type()).toList();
            var types = products.stream().map(p -> p.trade().type()).distinct().toList();
            int pages = NpcDialog.pages(group.size(), 24);
            var rows = new ArrayList<NpcDialog.Entry>();
            if (types.size() > 1) for (var type : types) {
                var tab = Component.text(switch (type) {
                    case SELL -> "販売";
                    case BUY -> "買取";
                    case QUEST -> "クエスト";
                });
                rows.add(new NpcDialog.Entry(type == view.type() ? tab.color(NpcDialog.GOLD) : tab,
                        Component.empty(), () -> show(new View(type, 0, null, 1), ""), NpcDialog.Slot.TAB, null));
            }
            String money;
            try {
                money = amount(balances.get(player.getUniqueId()));
            } catch (SQLException e) {
                player.sendMessage(GameError.format("残高を取得できません。一覧を開き直してください。"));
                return;
            }
            var body = Component.text("所持金 ").append(Component.text(money, NpcDialog.GOLD))
                    .append(Component.text("　" + (view.page()+1) + " / " + pages + "　" + result));
            var chosen = view.selected();
            var page = group.stream().skip(view.page()*24L).limit(24).toList();
            for (var product : page) {
                var label = product.name();
                long price = view.type() == TradeFileDefinition.Type.SELL
                        ? product.trade().costs().currencyCost() : product.trade().currencyReward();
                if (price > 0) label = label.append(Component.text(" " + amount(price)));
                if (product == chosen) label = label.color(NpcDialog.GOLD).decorate(net.kyori.adventure.text.format.TextDecoration.UNDERLINED);
                rows.add(new NpcDialog.Entry(label, product.terms(),
                        () -> show(new View(view.type(), view.page(), product, 1), ""), NpcDialog.Slot.ROW,
                        product.offer().display().getType().getKey().getKey()));
            }
            NpcDialog.navigation(rows, view.page(), pages, i -> show(new View(view.type(), i, null, 1), ""));
            int columns = NpcDialog.columns(rows, page.size() > 6 ? 6 : 3);
            if (chosen != null) {
                body = body.appendNewline().append(chosen.name().color(NpcDialog.GOLD))
                        .append(Component.text("　1回分")).appendNewline().append(chosen.terms());
                if (view.quantity() > 1) rows.add(new NpcDialog.Entry(NpcDialog.Slot.LESS, "−", () -> quantity(view, -1)));
                if (view.quantity() < 64) rows.add(new NpcDialog.Entry(NpcDialog.Slot.MORE, "＋", () -> quantity(view, 1)));
                rows.add(new NpcDialog.Entry(NpcDialog.Slot.COUNT, "取引回数", () -> count(view)));
                String action = switch (view.type()) {
                    case SELL -> "購入";
                    case BUY -> "売却";
                    case QUEST -> "納品";
                };
                rows.add(new NpcDialog.Entry(NpcDialog.Slot.EXECUTE, action + " " + view.quantity() + "回", () -> execute(view, view.quantity())));
            } else body = body.appendNewline().append(Component.text("取引を選んでください"));
            var screen = switch (view.type()) {
                case SELL -> NpcDialog.Screen.SALES;
                case BUY -> NpcDialog.Screen.TRADE;
                case QUEST -> NpcDialog.Screen.QUEST;
            };
            dialogs.show(player, screen, stored.name(), body, chosen == null ? null : chosen.offer().display(),
                    rows, Math.min(rows.size(), columns));
        }

        void quantity(View view, int delta) {
            show(new View(view.type(), view.page(), view.selected(), view.quantity()+delta), "");
        }

        void count(View view) {
            var rows = new ArrayList<NpcDialog.Entry>();
            for (int n : List.of(1,8,16,32,64)) rows.add(new NpcDialog.Entry(n + "回", () -> execute(view, n)));
            rows.add(new NpcDialog.Entry(NpcDialog.Slot.BACK, "戻る", () -> show(view, "")));
            var product = view.selected();
            dialogs.show(player, NpcDialog.Screen.COUNT, "取引回数の選択",
                    product.name().append(Component.text("　1回分")).appendNewline().append(product.terms()),
                    product.offer().display(), rows, 3);
        }

        void execute(View view, int count) {
            var request = new TradeRequest(player, npc.getUniqueId(), stored.id(), view.selected().offer().tradeId());
            var batch = TradeBatch.run(count, () -> {
                try {
                    if (!player.isOnline() || !npc.isValid() || !npc.getWorld().equals(player.getWorld())
                            || npc.getLocation().distanceSquared(player.getLocation()) > 36
                            || !stored.id().equals(NpcSpawner.definitionId(npc))
                            || definitions.npcForDisplay(stored.id()).filter(stored::equals).isEmpty()) {
                        player.sendMessage(GameError.format("取引条件が変わりました。NPCを開き直してください。"));
                        return Result.EXECUTION_ERROR;
                    }
                    return dispatcher.run(request);
                } catch (SQLException e) {
                    player.sendMessage(GameError.format("取引条件を確認できません。運営へ連絡してください。"));
                    return Result.EXECUTION_ERROR;
                }
            });
            String summary = "成立 " + batch.completed() + " / " + count + "回";
            player.sendMessage(summary);
            switch (batch.last()) {
                case PAYMENT_UNCERTAIN, DELIVERY_UNCERTAIN, RECOVERY_PENDING, EXECUTION_ERROR -> { }
                default -> show(view, summary);
            }
        }
    }

    private String amount(long value) {
        return String.format(java.util.Locale.ROOT, "%,d %s", value, currency.unit());
    }

    /** The display list of one NPC, skipping entries whose display item or trade cannot be built. */
    private List<MerchantView.Offer> offers(NpcFileDefinition npc) throws SQLException {
        var keys = new java.util.HashSet<String>();
        for (var offer : npc.offers()) {
            var trade = offer.definition();
            if (trade == null) continue;
            keys.add(offer.viewItemId());
            trade.costs().items().forEach(item -> keys.add(item.key()));
            trade.itemRewards().forEach(item -> keys.add(item.key()));
        }
        keys.removeIf(key -> Material.matchMaterial(key) != null);
        var custom = items.forDisplay(keys);
        var offers = new ArrayList<MerchantView.Offer>();
        int order = 0;
        for (var offer : npc.offers()) {
            var trade = offer.definition();
            if (trade == null) continue;
            Material material = Material.matchMaterial(offer.viewItemId());
            var definition = custom.get(offer.viewItemId());
            ItemStack item = material != null ? new ItemStack(material)
                    : definition == null ? null : factory.create(definition);
            if (item == null) continue;
            offers.add(new MerchantView.Offer(offer.tradeId(), order++, decorate(item, trade, currency, key -> {
                var original = custom.get(key);
                if (original != null) return Component.text(original.displayName());
                Material vanilla = Material.matchMaterial(key);
                return vanilla == null ? Component.text(key) : itemName(vanilla);
            }, offer.viewName(), settings.type() == jp.tyokore.kenkoku.domain.npc.NpcGuiType.ORIGINAL)));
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
        return decorate(item, trade, currency, itemNames, viewName, false);
    }

    private static ItemStack decorate(ItemStack item, TradeFileDefinition trade, CurrencySettings currency,
            Function<String, Component> itemNames, String viewName, boolean compact) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.displayName(Component.text(viewName != null ? viewName : trade.title()));
        var lore = new ArrayList<Component>();
        lore.add(Component.text("■ 種別: ", NamedTextColor.GRAY).append(Component.text(switch (trade.type()) {
            case QUEST -> "クエスト";
            case SELL -> "販売";
            case BUY -> "買取";
        }, NamedTextColor.AQUA)));
        appendTerms(lore, "支払い", trade.costs().currencyCost(), trade.costs().items(), currency, itemNames, compact);
        appendTerms(lore, "受取", trade.currencyReward(), trade.itemRewards(), currency, itemNames, compact);
        if (trade.type() == TradeFileDefinition.Type.QUEST) {
            lore.add(Component.text("■ 回数上限: ", NamedTextColor.GRAY)
                    .append(Component.text(String.valueOf(trade.limit()), NamedTextColor.YELLOW)));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static void appendTerms(List<Component> lore, String label, long amount, List<ItemAmount> items,
            CurrencySettings currency, Function<String, Component> itemNames, boolean compact) {
        int start = lore.size();
        if (!compact) lore.add(Component.text("## " + label, NamedTextColor.YELLOW));
        var bullet = Component.text("- ", NamedTextColor.WHITE);
        if (amount > 0) {
            String value = compact ? String.format(java.util.Locale.ROOT, "%,d %s", amount, currency.unit())
                    : currency.display(amount);
            lore.add(bullet.append(Component.text(value)));
        }
        for (ItemAmount item : items) {
            lore.add(bullet.append(itemNames.apply(item.key())).append(Component.text(" x" + item.amount())));
        }
        if (amount == 0 && items.isEmpty()) lore.add(bullet.append(Component.text("なし")));
        if (compact) lore.set(start, Component.text(label + " ", NpcDialog.GOLD).append(lore.get(start)));
    }

    /**
     * A vanilla item is a translatable component, so every client shows its own language.
     * Original identifiers have no client translation and stay as written.
     */
    static Component itemName(Material material) {
        return Component.translatable(material.translationKey());
    }
}
