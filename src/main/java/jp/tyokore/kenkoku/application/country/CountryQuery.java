package jp.tyokore.kenkoku.application.country;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;

/** Read access to countries and memberships for other features. */
public final class CountryQuery {
    private final CountryRepository countries;
    private final NationalityRepository nationalities;

    public CountryQuery(CountryRepository countries, NationalityRepository nationalities) {
        this.countries = Objects.requireNonNull(countries);
        this.nationalities = Objects.requireNonNull(nationalities);
    }

    /**
     * The player's current country. Empty when unaffiliated, and also when the
     * stored membership points at a logically deleted country.
     */
    public Optional<Country> countryOf(UUID player) throws SQLException {
        OptionalInt id = nationalities.countryOf(player);
        return id.isEmpty() ? Optional.empty() : countries.find(id.getAsInt());
    }

    /** All active countries with their kings. */
    public List<Country> countries() throws SQLException {
        return countries.all();
    }
}
