package jp.tyokore.kenkoku.application.country;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryDeletionTest {
    @TempDir Path directory;

    @Test void deletionReleasesMembersKeepsHistoryAndSurvivesReopening() throws Exception {
        var firstKing = UUID.randomUUID();
        var secondKing = UUID.randomUUID();
        var member = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of(firstKing, secondKing)));
            countries.save(new Country(2, "隣国", List.of()));
            var nationalities = new NationalityRepository(store);
            nationalities.assign(member, 1);
            var service = new CountryService(countries, nationalities, new NationalityHistoryRepository(store));

            assertEquals(List.of(member), service.delete(1));

            assertTrue(countries.find(1).isEmpty());
            var kept = countries.findAny(1).orElseThrow();
            assertEquals("建国", kept.name());
            assertEquals(2, kept.kings().size());
            assertTrue(nationalities.countryOf(member).isEmpty());
            nationalities.assign(member, 2);
            assertEquals(OptionalInt.of(2), nationalities.countryOf(member));
        }
        try (var store = JdbcStore.open(directory)) {
            assertTrue(new CountryRepository(store).find(1).isEmpty());
            assertEquals(1, new CountryRepository(store).all().size());
            var entries = new NationalityHistoryRepository(store).entries(member);
            assertEquals(1, entries.size());
            assertEquals(1, entries.getFirst().countryId());
        }
    }

    @Test void rejectsUnknownCountries() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var service = new CountryService(new CountryRepository(store), new NationalityRepository(store),
                    new NationalityHistoryRepository(store));
            assertThrows(IllegalArgumentException.class, () -> service.delete(9));
        }
    }
}
