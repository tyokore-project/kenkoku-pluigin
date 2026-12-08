package jp.tyokore.kenkoku.presentation.trade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;

public final class MerchantView {
    public static final NamespacedKey DISPLAY_KEY = new NamespacedKey("kenkoku", "display_trade_id");

    static final NamespacedKey VIEW_KEY = new NamespacedKey("kenkoku", "trade_view");

    public record Offer(int tradeId, int order, ItemStack display) {
        public Offer {
            if (tradeId <= 0 || order < 0) throw new IllegalArgumentException("Invalid trade ID or order");
            Objects.requireNonNull(display);
        }
    }

    private final String viewId = UUID.randomUUID().toString();
    private final Merchant merchant;
    private final List<Integer> tradeIds;
    private final List<MerchantRecipe> recipes;

    public MerchantView(Merchant merchant, List<Offer> offers, ItemStack ticket) {
        this.merchant = Objects.requireNonNull(merchant);
        var ids = new HashSet<Integer>();
        var orders = new HashSet<Integer>();
        for (Offer offer : offers) {
            if (!ids.add(offer.tradeId()) || !orders.add(offer.order())) {
                throw new IllegalArgumentException("Duplicate trade ID or display order");
            }
        }
        var ordered = offers.stream().sorted(Comparator.comparingInt(Offer::order)).toList();
        tradeIds = ordered.stream().map(Offer::tradeId).toList();
        var built = new ArrayList<MerchantRecipe>();
        for (Offer offer : ordered) {
            ItemStack display = offer.display().clone();
            var meta = display.getItemMeta();
            if (meta == null) throw new IllegalArgumentException("Trade display must support metadata");
            meta.getPersistentDataContainer().set(DISPLAY_KEY, PersistentDataType.INTEGER, offer.tradeId());
            meta.getPersistentDataContainer().set(VIEW_KEY, PersistentDataType.STRING, viewId);
            if (!display.setItemMeta(meta)) throw new IllegalArgumentException("Trade display rejected metadata");
            var recipe = new MerchantRecipe(display, 0, Integer.MAX_VALUE, false, 0, 0f, true);
            recipe.addIngredient(ticket.clone());
            built.add(recipe);
        }
        recipes = List.copyOf(built);
        merchant.setRecipes(recipes);
    }

    String viewId() { return viewId; }

    public Merchant merchant() { return merchant; }
    public List<MerchantRecipe> recipes() { return recipes; }

    public Integer tradeId(int recipeIndex) {
        return recipeIndex >= 0 && recipeIndex < tradeIds.size() ? tradeIds.get(recipeIndex) : null;
    }
}
