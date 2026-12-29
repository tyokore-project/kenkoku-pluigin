package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.CountryName;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryRepositoryTest {
    @TempDir Path directory;

    @Test void createRejectsExistingAndDeletedIdsWithoutChangingKings() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.create(1, "Town");
            countries.save(new Country(1, "Town", List.of(UUID.randomUUID())));
            var before = countries.find(1).orElseThrow();
            assertEquals(1, before.kings().size());
            for (String name : List.of("Town", "Other")) {
                var error = assertThrows(IllegalArgumentException.class, () -> countries.create(1, name));
                assertTrue(error.getMessage().contains("国ID"));
                assertEquals(before, countries.find(1).orElseThrow());
            }
            assertThrows(IllegalArgumentException.class, () -> countries.create(2, "town"));
            countries.delete(1);
            assertThrows(IllegalArgumentException.class, () -> countries.create(1, "Other"));
            assertTrue(countries.find(1).isEmpty());
        }
    }

    @Test void activeNamesAreOrderedAndDoNotReadKings() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(8, "New Town", List.of(UUID.randomUUID())));
            countries.save(new Country(2, "隣国", List.of()));
            countries.save(new Country(3, "旧国", List.of()));
            countries.delete(3);
            // Make any accidental king lookup fail in this isolated database.
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE country_kings RENAME TO hidden_kings");
                }
                return null;
            });
            assertEquals(List.of(new CountryName(2, "隣国"), new CountryName(8, "New Town")),
                    countries.activeNames());
        }
    }

    @Test void changesOnlyTheLastKingRoleAndKeepsNationality() throws Exception {
        var player = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            var members = new NationalityRepository(store);
            var roles = new jp.tyokore.kenkoku.infrastructure.role.RoleRepository(store);
            countries.save(new Country(1, "New Town", List.of()));
            countries.save(new Country(2, "隣国", List.of(player)));
            roles.assign(player, "citizen");
            countries.addKing(1, player, true);
            assertEquals(List.of("citizen", "king"), roles.rolesOf(player));
            assertThrows(IllegalArgumentException.class, () -> countries.addKing(1, player, true));
            countries.removeKing(2, player);
            assertThrows(IllegalArgumentException.class, () -> countries.removeKing(2, player));
            assertTrue(roles.rolesOf(player).contains("king"));
            countries.removeKing(1, player);
            assertEquals(List.of("citizen"), roles.rolesOf(player));
            assertEquals(1, members.countryOf(player).orElseThrow());
            assertTrue(countries.find(1).orElseThrow().kings().isEmpty());
            var conflict = assertThrows(IllegalArgumentException.class, () -> countries.addKing(2, player, true));
            assertTrue(conflict.getMessage().contains("New Town"));
            assertTrue(countries.find(2).orElseThrow().kings().isEmpty());
            countries.addKing(1, player, true);
            assertEquals(List.of("citizen", "king"), roles.rolesOf(player));
        }
    }

    @Test void failedRoleWriteRollsBackKingAndMembership() throws Exception {
        var player = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            var members = new NationalityRepository(store);
            countries.save(new Country(1, "国", List.of()));
            // No player_roles table: the final write fails.
            assertThrows(SQLException.class, () -> countries.addKing(1, player, true));
            assertTrue(countries.find(1).orElseThrow().kings().isEmpty());
            assertTrue(members.countryOf(player).isEmpty());
        }
    }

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
