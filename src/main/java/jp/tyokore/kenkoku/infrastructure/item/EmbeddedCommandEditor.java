package jp.tyokore.kenkoku.infrastructure.item;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Writes the trigger, commands and removal flag embedded in an item's data. Operators only. */
public final class EmbeddedCommandEditor {
    public static final String PERMISSION = "kenkoku.item.admin";
    public static final NamespacedKey TRIGGER_KEY = new NamespacedKey("kenkoku", "embedded_command_trigger");
    public static final NamespacedKey COMMANDS_KEY = new NamespacedKey("kenkoku", "embedded_commands");
    public static final NamespacedKey CONSUME_KEY = new NamespacedKey("kenkoku", "embedded_consume");

    /** What fires the commands. One trigger applies per item. */
    public enum Trigger {
        /** Any way the item enters the inventory: pickup, slot change, cursor or a plugin grant. */
        ACQUIRE,
        /** Picked up from the ground. */
        PICKUP,
        /** Right-clicked in the hand. */
        USE,
        /** Eaten or drunk. */
        CONSUME,
        /** Dropped from the inventory. */
        DROP
    }

    public record EmbeddedCommand(Trigger trigger, boolean consume, List<String> commands) {
        public EmbeddedCommand {
            Objects.requireNonNull(trigger);
            commands = List.copyOf(commands);
            if (commands.isEmpty()) throw new IllegalArgumentException("At least one command is required");
            for (String command : commands) {
                if (command == null || command.isBlank()) {
                    throw new IllegalArgumentException("Commands must not be blank");
                }
                if (command.contains("\n")) {
                    throw new IllegalArgumentException("Commands must not contain line breaks");
                }
            }
        }
    }

    public void write(CommandSender sender, ItemStack item, EmbeddedCommand embedded) {
        requireAdmin(sender);
        Objects.requireNonNull(item);
        Objects.requireNonNull(embedded);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        var data = meta.getPersistentDataContainer();
        data.set(TRIGGER_KEY, PersistentDataType.STRING, embedded.trigger().name());
        data.set(COMMANDS_KEY, PersistentDataType.STRING, String.join("\n", embedded.commands()));
        data.set(CONSUME_KEY, PersistentDataType.BYTE, (byte) (embedded.consume() ? 1 : 0));
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
    }

    public void clear(CommandSender sender, ItemStack item) {
        requireAdmin(sender);
        Objects.requireNonNull(item);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        var data = meta.getPersistentDataContainer();
        data.remove(TRIGGER_KEY);
        data.remove(COMMANDS_KEY);
        data.remove(CONSUME_KEY);
        if (!item.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
    }

    public static Optional<EmbeddedCommand> read(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return Optional.empty();
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return Optional.empty();
        var data = meta.getPersistentDataContainer();
        String trigger = data.get(TRIGGER_KEY, PersistentDataType.STRING);
        String commands = data.get(COMMANDS_KEY, PersistentDataType.STRING);
        if (trigger == null || commands == null) return Optional.empty();
        Byte consume = data.get(CONSUME_KEY, PersistentDataType.BYTE);
        return Optional.of(new EmbeddedCommand(Trigger.valueOf(trigger),
                consume != null && consume != 0, List.of(commands.split("\n", -1))));
    }

    private static void requireAdmin(CommandSender sender) {
        if (sender == null || !sender.hasPermission(PERMISSION)) {
            throw new IllegalArgumentException("Embedding commands requires operator permission");
        }
    }
}
