package jp.tyokore.kenkoku.application.country;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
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
            var service = new CountryService(countries);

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

    @Test void aFailureWhileDeletingRollsBackMembersHistoryAndCountry() throws Exception {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var nationalities = new NationalityRepository(store);
            nationalities.assign(first, 1);
            nationalities.assign(second, 1);
            var history = new NationalityHistoryRepository(store);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("""
                        CREATE TRIGGER fail_country_delete BEFORE UPDATE OF deleted ON countries
                        WHEN NEW.deleted = 1
                        BEGIN SELECT RAISE(ABORT, 'injected country failure'); END
                        """);
                }
                return null;
            });
            var service = new CountryService(countries);

            assertThrows(SQLException.class, () -> service.delete(1));

            assertEquals(Set.of(first, second), Set.copyOf(nationalities.members(1)));
            assertTrue(history.entriesByCountry(1).isEmpty());
            assertTrue(countries.find(1).isPresent());
        }
    }

    @Test void rejectsUnknownCountries() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var service = new CountryService(new CountryRepository(store));
            assertThrows(IllegalArgumentException.class, () -> service.delete(9));
        }
    }
}
