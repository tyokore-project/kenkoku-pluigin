package jp.tyokore.kenkoku.presentation.point;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints;
import jp.tyokore.kenkoku.infrastructure.point.PointRegistrationItem;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.UncertainTransactionException;
import jp.tyokore.kenkoku.presentation.command.GameError;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class PointRegistrationMenu implements Listener {
    private final PlayerPoints points;
    private final long price;
    private final Runnable closePointViews;
    private final Logger logger;

    public PointRegistrationMenu(PlayerPoints points, long price, Runnable closePointViews, Logger logger) {
        this.points = points;
        if (price < 0) throw new IllegalArgumentException("Invalid price");
        this.price = price;
        this.closePointViews = closePointViews;
        this.logger = logger;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!PointRegistrationItem.isRegistrationItem(event.getItem())) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        var submit = ActionButton.builder(Component.text("現在地を登録"))
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience == player) confirm(player, response.getText("name"));
                }, ClickCallback.Options.builder().uses(1).build())).build();
        var cancel = ActionButton.builder(Component.text("キャンセル")).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("ポイント登録（登録券1枚と " + price + " G）"))
                        .inputs(List.of(DialogInput.text("name", Component.text("ポイント名")).build()))
                        .canCloseWithEscape(true).afterAction(DialogBase.DialogAfterAction.CLOSE).build())
                .type(DialogType.multiAction(List.of(submit, cancel)).columns(1).build())));
    }

    boolean confirm(Player player, String rawName) {
        if (!player.isOnline()) return false;
        String name = rawName == null ? "" : rawName.strip();
        if (name.isBlank()) {
            player.sendMessage(GameError.format("ポイント名を入力してください。"));
            return false;
        }
        var location = player.getLocation();
        World world = location == null ? null : location.getWorld();
        if (world == null) {
            player.sendMessage(GameError.format("現在地を取得できません。"));
            return false;
        }
        TeleportPoint point;
        try {
            point = new TeleportPoint(name, world.getName(), world.getKey().toString(),
                    location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch(),
                    null, 0L);
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format("ポイント名または位置を確認してください。"));
            return false;
        }
        var inventory = player.getInventory();
        int slot = -1;
        ItemStack held = null;
        for (int i = 0; i < inventory.getSize(); i++) {
            var item = inventory.getItem(i);
            if (item != null && item.getAmount() >= 1 && PointRegistrationItem.isRegistrationItem(item)) {
                slot = i;
                held = item;
                break;
            }
        }
        if (held == null) {
            player.sendMessage(GameError.format("ポイント登録券を持っていません。"));
            return false;
        }
        // Hold one item before registering; only an uncertain outcome keeps it held.
        var remaining = held.getAmount() == 1 ? null : held.clone();
        if (remaining != null) remaining.setAmount(held.getAmount() - 1);
        inventory.setItem(slot, remaining);
        PlayerPoints.Result result;
        try {
            result = points.register(player.getUniqueId(), point);
        } catch (UncertainTransactionException e) {
            logger.severe("Point registration item held for reconciliation: player="
                    + player.getUniqueId() + " point=" + name);
            player.sendMessage(GameError.format("登録結果が未確定です。再操作せず運営に連絡してください。"));
            return false;
        } catch (SQLException | RuntimeException e) {
            inventory.setItem(slot, held);
            logger.log(Level.SEVERE, "Point registration failed", e);
            player.sendMessage(GameError.format("ポイントの登録に失敗しました。"));
            return false;
        }
        if (result == PlayerPoints.Result.OK) {
            closePointViews.run();
            player.sendMessage("§aポイント '" + name + "' を登録しました（料金 " + price + "）");
            return true;
        }
        inventory.setItem(slot, held);
        player.sendMessage(GameError.format(reason(result)));
        return false;
    }

    private static String reason(PlayerPoints.Result result) {
        if (result == null) return "ポイントの登録に失敗しました。";
        return switch (result) {
            case DENIED -> "登録できませんでした。権限を確認してください。";
            case TOO_CLOSE -> "近くにポイントがあります。場所を変えて登録してください。";
            case DUPLICATE -> "同じ名前のポイントがあります。別の名前を指定してください。";
            case LIMIT -> "登録できるポイントの上限に達しています。";
            case INSUFFICIENT -> "費用が足りません。";
            case INVALID -> "ポイント名または位置を確認してください。";
            case OK -> "ポイントの登録に失敗しました。";
        };
    }
}
