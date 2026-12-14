package jp.tyokore.kenkoku.presentation.npc;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

/**
 * Original GUI for the Java edition: a dialog with one button per entry.
 * The Bedrock edition needs its own resource pack and is not drawn here.
 */
public final class NpcDialog {
    /** One selectable row: what it shows and what it does. */
    public record Entry(Component label, Component tooltip, Runnable action) {}

    /** Lets the listeners stay testable without the dialog registry. */
    @FunctionalInterface
    public interface Presenter {
        void show(Player player, Component title, List<Entry> entries);
    }

    private NpcDialog() {}

    public static void show(Player player, Component title, List<Entry> entries) {
        var actions = entries.stream().map(NpcDialog::button).toList();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build())
                .type(DialogType.multiAction(actions).columns(1).build()));
        player.showDialog(dialog);
    }

    private static ActionButton button(Entry entry) {
        return ActionButton.builder(entry.label())
                .tooltip(entry.tooltip())
                .width(256)
                .action(DialogAction.customClick(
                        (response, audience) -> entry.action().run(),
                        ClickCallback.Options.builder().uses(1).build()))
                .build();
    }
}
