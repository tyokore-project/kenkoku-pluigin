package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryDefinitionWriterTest {
    @TempDir Path directory;

    private final CountryDefinitionWriter writer = new CountryDefinitionWriter();
    private final Country country = new Country(3, "建国", List.of(UUID.randomUUID(), UUID.randomUUID()));

    @Test void writesFilesThatTheReaderParsesBack() throws Exception {
        for (String format : List.of("hocon", "json", "yaml")) {
            Path file = directory.resolve(country.id() + CountryDefinitionWriter.extension(format));

            writer.write(file, country, format);

            var root = NpcDefinitionReader.parse(file,
                    NpcDefinitionReader.Format.valueOf(format.toUpperCase(java.util.Locale.ROOT)));
            assertEquals(3, ((Number) root.get("id").unwrapped()).intValue());
            assertEquals("建国", root.get("name").unwrapped());
            assertEquals(country.kings().stream().map(UUID::toString).toList(),
                    ((com.typesafe.config.ConfigList) root.get("kings")).stream()
                            .map(value -> value.unwrapped()).toList());
        }
    }

    @Test void rejectsCsv() {
        assertThrows(IllegalArgumentException.class, () -> CountryDefinitionWriter.extension("csv"));
        assertThrows(IllegalArgumentException.class, () -> writer.render(country, "csv"));
    }
}
