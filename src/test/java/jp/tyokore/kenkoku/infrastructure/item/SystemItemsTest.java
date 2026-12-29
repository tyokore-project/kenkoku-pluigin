package jp.tyokore.kenkoku.infrastructure.item;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SystemItemsTest {
    @TempDir Path directory;

    @AfterEach void reset() {
        SystemItems.reset();
    }

    @Test void keepsTheDefaultsWhenFilesAreMissing() throws Exception {
        SystemItems.load(directory);

        assertEquals(Material.PAPER, SystemItems.banknote().material());
        assertEquals("お財布", SystemItems.wallet().name());
        assertEquals(Material.PAPER, SystemItems.countryInvitation().material());
        assertEquals("招待状", SystemItems.countryInvitation().name());
        assertEquals(List.of("右クリック / タップで招待を確認"), SystemItems.countryInvitation().lore());
        assertEquals(Material.BOOK, SystemItems.countryManagement().material());
        assertEquals("国管理の帳簿", SystemItems.countryManagement().name());
        assertEquals(List.of("右クリック / タップで国を管理"), SystemItems.countryManagement().lore());
        assertEquals(Material.WANDERING_TRADER_SPAWN_EGG, SystemItems.tradeTicket().material());
        assertEquals("取引チケット", SystemItems.tradeTicket().name());
        assertEquals(List.of(), SystemItems.tradeTicket().lore());
        assertEquals(Material.NAME_TAG, SystemItems.pointRegister().material());
        assertEquals("ポイント登録券", SystemItems.pointRegister().name());
        assertEquals(List.of("右クリック / タップで現在地を登録"), SystemItems.pointRegister().lore());
    }

    @Test void readsThePointRegisterDefinition() throws Exception {
        Files.writeString(directory.resolve("point_register.conf"), """
            material = "minecraft:paper"
            name = "登録券"
            lore = ["登録する"]
            """);

        SystemItems.load(directory);

        assertEquals(Material.PAPER, SystemItems.pointRegister().material());
        assertEquals("登録券", SystemItems.pointRegister().name());
        assertEquals(List.of("登録する"), SystemItems.pointRegister().lore());
    }

    @Test void readsTheCountryManagementAndTradeTicketDefinitions() throws Exception {
        Files.writeString(directory.resolve("country_management.conf"), """
            material = "minecraft:written_book"
            name = "帳簿"
            lore = ["国を開く"]
            """);
        Files.writeString(directory.resolve("trade_ticket.conf"), """
            material = "minecraft:paper"
            name = "チケット"
            lore = ["取引する"]
            """);

        SystemItems.load(directory);

        assertEquals(Material.WRITTEN_BOOK, SystemItems.countryManagement().material());
        assertEquals("帳簿", SystemItems.countryManagement().name());
        assertEquals(List.of("国を開く"), SystemItems.countryManagement().lore());
        assertEquals(Material.PAPER, SystemItems.tradeTicket().material());
        assertEquals("チケット", SystemItems.tradeTicket().name());
        assertEquals(List.of("取引する"), SystemItems.tradeTicket().lore());
        var meta = mock(ItemMeta.class);
        when(meta.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        try (var items = mockConstruction(ItemStack.class, (item, context) -> {
            when(item.getItemMeta()).thenReturn(meta);
            when(item.setItemMeta(meta)).thenReturn(true);
        })) {
            TradeTicket.create();
            verify(meta).lore(List.of(OriginalItemFactory.loreLine("取引する")));
        }
    }

    @Test void readsTheInvitationDefinition() throws Exception {
        Files.writeString(directory.resolve("country_invitation.conf"), """
            material = "minecraft:paper"
            name = "招待状"
            lore = ["タップで確認"]
            """);

        SystemItems.load(directory);

        assertEquals("招待状", SystemItems.countryInvitation().name());
        assertEquals(List.of("タップで確認"), SystemItems.countryInvitation().lore());
    }

    @Test void readsDefinitionsAndRendersPlaceholders() throws Exception {
        Files.writeString(directory.resolve("banknote.conf"), """
            material = "minecraft:paper"
            name = "%currency% %value%%unit%"
            lore = ["%value% を入金"]
            """);

        SystemItems.load(directory);

        var definition = SystemItems.banknote();
        var values = Map.of("currency", "コイン", "value", "100", "unit", "G");
        assertEquals("コイン 100G", definition.renderName(values));
        assertEquals(List.of("100 を入金"), definition.renderLore(values));
    }

    @Test void rejectsAnUnknownMaterial() throws Exception {
        Files.writeString(directory.resolve("wallet.conf"), """
            material = "minecraft:not_an_item"
            name = "お財布"
            """);

        assertThrows(IllegalArgumentException.class, () -> SystemItems.load(directory));
    }
}
