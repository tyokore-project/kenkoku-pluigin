package jp.tyokore.kenkoku.infrastructure.currency;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CurrencySettingsTest {
    @Test void readsNamesAndUnitsWithoutHardcodedDisplay() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("currency:\n  name: 共通通貨\n  unit: 円\n");
        var settings = CurrencySettings.from(config);
        assertEquals("共通通貨", settings.name());
        assertEquals("42 円", settings.display(42));
        assertEquals("所持金: 42 円", settings.balance(42));
        config.set("currency.unit", "coin");
        assertEquals("42 coin", CurrencySettings.from(config).display(42));
    }
    @Test void rejectsMissingOrEmptyConfiguration() {
        var config = new YamlConfiguration();
        assertThrows(IllegalArgumentException.class, () -> CurrencySettings.from(config));
        config.set("currency.name", "共通");
        config.set("currency.unit", " ");
        assertThrows(IllegalArgumentException.class, () -> CurrencySettings.from(config));
    }
}
