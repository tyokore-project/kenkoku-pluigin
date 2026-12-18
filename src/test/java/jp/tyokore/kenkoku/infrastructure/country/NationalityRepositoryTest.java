package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NationalityRepositoryTest {
    @TempDir Path directory;

    @Test void limitsEachPlayerToOneCountryAndSurvivesReopening() throws Exception {
        var player = UUID.randomUUID();
        var other = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.save(new Country(2, "隣国", List.of()));
            var nationalities = new NationalityRepository(store);

            nationalities.assign(player, 1);
            assertThrows(IllegalArgumentException.class, () -> nationalities.assign(player, 2));
            assertEquals(OptionalInt.of(1), nationalities.countryOf(player));
            nationalities.assign(other, 1);
            assertEquals(java.util.Set.of(player, other), java.util.Set.copyOf(nationalities.members(1)));
        }
        try (var store = JdbcStore.open(directory)) {
            var nationalities = new NationalityRepository(store);
            assertEquals(OptionalInt.of(1), nationalities.countryOf(player));
            nationalities.leave(player);
            assertTrue(nationalities.countryOf(player).isEmpty());
            nationalities.assign(player, 2);
            assertEquals(OptionalInt.of(2), nationalities.countryOf(player));
        }
    }

    @Test void leavingRecordsTheHistoryOnceAndRemovesTheMembership() throws Exception {
        var player = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).save(new Country(1, "建国", List.of()));
            var nationalities = new NationalityRepository(store);
            var history = new NationalityHistoryRepository(store);
            nationalities.assign(player, 1);

            nationalities.leaveRecordingHistory(player, 123L);
            nationalities.leaveRecordingHistory(player, 456L);

            assertTrue(nationalities.countryOf(player).isEmpty());
            var entries = history.entries(player);
            assertEquals(1, entries.size());
            assertEquals(1, entries.getFirst().countryId());
            assertEquals(123L, entries.getFirst().leftAt());
        }
    }

    @Test void aFailedHistoryInsertKeepsTheMembership() throws Exception {
        var player = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).save(new Country(1, "建国", List.of()));
            var nationalities = new NationalityRepository(store);
            var history = new NationalityHistoryRepository(store);
            nationalities.assign(player, 1);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("""
                        CREATE TRIGGER fail_history BEFORE INSERT ON nationality_history
                        BEGIN SELECT RAISE(ABORT, 'injected history failure'); END
                        """);
                }
                return null;
            });

            assertThrows(SQLException.class, () -> nationalities.leaveRecordingHistory(player, 1L));

            assertEquals(OptionalInt.of(1), nationalities.countryOf(player));
            assertTrue(history.entries(player).isEmpty());
        }
    }

    @Test void rejectsUnregisteredAndDeletedCountries() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.delete(1);
            var nationalities = new NationalityRepository(store);
            assertThrows(IllegalArgumentException.class, () -> nationalities.assign(UUID.randomUUID(), 9));
            assertThrows(IllegalArgumentException.class, () -> nationalities.assign(UUID.randomUUID(), 1));
            assertThrows(IllegalArgumentException.class, () -> nationalities.assign(UUID.randomUUID(), 0));
        }
    }
}
