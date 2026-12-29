package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedConstruction;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CountryManagementItemTest {
    @TempDir Path directory;

    @AfterEach void reset() throws Exception {
        // 空のディレクトリを読み込ませると既定値に戻る（SystemItems.reset は別パッケージから呼べない）。
        SystemItems.load(directory.resolve("missing"));
    }

    @Test void usesTheConfiguredMaterialNameAndLore() throws Exception {
        Files.writeString(directory.resolve("country_management.conf"), """
            material = "minecraft:diamond"
            name = "王の帳簿"
            lore = ["王だけが使える"]
            """);
        SystemItems.load(directory);
        var constructedWith = new AtomicReference<Object>();

        try (MockedConstruction<ItemStack> construction = mockConstruction(ItemStack.class, (item, context) -> {
            constructedWith.set(context.arguments().get(0));
            ItemMeta meta = mock(ItemMeta.class);
            PersistentDataContainer data = mock(PersistentDataContainer.class);
            when(item.getItemMeta()).thenReturn(meta);
            when(item.setItemMeta(meta)).thenReturn(true);
            when(meta.getPersistentDataContainer()).thenReturn(data);
        })) {
            ItemStack item = CountryManagementItem.create();

            assertEquals(1, construction.constructed().size());
            assertSame(item, construction.constructed().get(0));
            assertEquals(Material.DIAMOND, constructedWith.get());
            ItemMeta meta = item.getItemMeta();
            verify(meta).displayName(Component.text("王の帳簿"));
            verify(meta).lore(List.of(OriginalItemFactory.loreLine("王だけが使える")));
        }
    }
}
