package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryRepositoryTest {
    @TempDir Path directory;

    @Test void keepsCoRulersApartFromOtherCountries() throws Exception {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var third = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var repository = new CountryRepository(store);
            repository.save(new Country(1, "建国", List.of(first, second)));
            repository.save(new Country(2, "隣国", List.of(third)));
        }
        try (var store = JdbcStore.open(directory)) {
            var repository = new CountryRepository(store);
            assertEquals(sorted(List.of(first, second)), sorted(repository.find(1).orElseThrow().kings()));
            assertEquals(List.of(third), repository.find(2).orElseThrow().kings());
            assertEquals(2, repository.all().size());

            repository.save(new Country(1, "建国", List.of(second)));
            assertEquals(List.of(second), repository.find(1).orElseThrow().kings());
        }
    }

    @Test void rejectsInvalidCountriesAndDuplicateNames() throws Exception {
        var king = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new Country(0, "建国", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Country(1, " ", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Country(1, "建国", List.of(king, king)));
        try (var store = JdbcStore.open(directory)) {
            var repository = new CountryRepository(store);
            repository.save(new Country(1, "建国", List.of()));
            assertThrows(IllegalArgumentException.class, () -> repository.save(new Country(2, "建国", List.of())));
            repository.save(new Country(3, "Test", List.of()));
            assertThrows(IllegalArgumentException.class, () -> repository.save(new Country(4, "test", List.of())));
            // A logically deleted country keeps its name.
            repository.delete(3);
            assertThrows(IllegalArgumentException.class, () -> repository.save(new Country(5, "test", List.of())));
        }
    }

    private static List<UUID> sorted(List<UUID> kings) {
        return kings.stream().sorted().toList();
    }
}
