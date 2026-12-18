package jp.tyokore.kenkoku.application.country;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;

/** Country operations that span the country, membership and history stores. */
public final class CountryService {
    private final CountryRepository countries;

    public CountryService(CountryRepository countries) {
        this.countries = Objects.requireNonNull(countries);
    }

    /**
     * Logically deletes the country, releases its members to no country and keeps
     * each released membership in the history, all in one storage transaction.
     */
    public List<UUID> delete(int countryId) throws SQLException {
        return countries.deleteReleasingMembers(countryId, System.currentTimeMillis());
    }
}
