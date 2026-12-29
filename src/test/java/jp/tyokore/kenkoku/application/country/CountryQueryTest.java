package jp.tyokore.kenkoku.application.country;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryQueryTest {
    @TempDir Path directory;

    @Test void reportsTheCurrentCountryAndNeverADeletedOne() throws Exception {
        var king = UUID.randomUUID();
        var secondKing = UUID.randomUUID();
        var player = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of(king, secondKing)));
            countries.save(new Country(2, "隣国", List.of()));
            var nationalities = new NationalityRepository(store);
            var query = new CountryQuery(countries, nationalities);

            assertTrue(query.countryOf(player).isEmpty());

            nationalities.assign(player, 1);
            var country = query.countryOf(player).orElseThrow();
            assertEquals("建国", country.name());
            assertEquals(2, country.kings().size());

            countries.delete(1);
            assertTrue(query.countryOf(player).isEmpty());
            assertEquals(List.of("隣国"), query.countries().stream().map(Country::name).toList());
        }
    }
}
