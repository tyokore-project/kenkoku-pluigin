package jp.tyokore.kenkoku.infrastructure.item;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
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
