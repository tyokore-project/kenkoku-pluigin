package jp.tyokore.kenkoku.application.country;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;

/** Country operations that span the country, membership and history stores. */
public final class CountryService {
    private final CountryRepository countries;
    private final NationalityRepository nationalities;
    private final NationalityHistoryRepository history;

    public CountryService(CountryRepository countries, NationalityRepository nationalities,
            NationalityHistoryRepository history) {
        this.countries = Objects.requireNonNull(countries);
        this.nationalities = Objects.requireNonNull(nationalities);
        this.history = Objects.requireNonNull(history);
    }

    /**
     * Logically deletes the country, releases its members to no country and keeps
     * each released membership in the history. The steps are not one transaction;
     * a failure midway can be repaired by running it again.
     */
    public List<UUID> delete(int countryId) throws SQLException {
        countries.find(countryId).orElseThrow(
                () -> new IllegalArgumentException("存在しない国 ID です: " + countryId));
        var released = new ArrayList<UUID>();
        for (UUID member : nationalities.members(countryId)) {
            history.record(member, countryId, System.currentTimeMillis());
            nationalities.leave(member);
            released.add(member);
        }
        countries.delete(countryId);
        return released;
    }
}
