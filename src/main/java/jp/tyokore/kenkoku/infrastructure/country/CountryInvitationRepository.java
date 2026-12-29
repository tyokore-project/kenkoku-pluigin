package jp.tyokore.kenkoku.infrastructure.country;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import jp.tyokore.kenkoku.domain.country.CountryInvitation.AcceptResult;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Pending country invitations, one row per country and invitee. */
public final class CountryInvitationRepository {
    private static final String COLUMNS = "country_id, invitee_uuid, inviter_uuid, created_at, expires_at";

    private final JdbcStore store;

    public CountryInvitationRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            CountrySchema.createInvitations(connection);
            return null;
        });
    }

    /** Adds the invitation, replacing any earlier one for the same country and invitee. */
    public void save(CountryInvitation invitation) throws SQLException {
        Objects.requireNonNull(invitation);
        store.execute(connection -> {
            String sql = "INSERT INTO country_invitations (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?)"
                    + store.dialect().upsert("country_id, invitee_uuid",
                            "inviter_uuid = excluded.inviter_uuid, created_at = excluded.created_at, "
                                    + "expires_at = excluded.expires_at");
            try (var insert = connection.prepareStatement(sql)) {
                insert.setInt(1, invitation.countryId());
                insert.setString(2, invitation.invitee().toString());
                insert.setString(3, invitation.inviter().toString());
                insert.setLong(4, invitation.createdAt());
                insert.setLong(5, invitation.expiresAt());
                insert.executeUpdate();
            }
            return null;
        });
    }

    public Optional<CountryInvitation> find(int countryId, UUID invitee) throws SQLException {
        Objects.requireNonNull(invitee);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM country_invitations WHERE country_id = ? AND invitee_uuid = ?")) {
                statement.setInt(1, countryId);
                statement.setString(2, invitee.toString());
                try (var result = statement.executeQuery()) {
                    return result.next() ? Optional.of(read(result)) : Optional.empty();
                }
            }
        });
    }

    public AcceptResult accept(int countryId, UUID invitee, long now) throws SQLException {
        return store.transaction(connection -> {
            boolean active = NationalityRepository.lockActiveCountry(connection, store.dialect(), countryId);
            CountryInvitation invitation;
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM country_invitations WHERE country_id = ? AND invitee_uuid = ?"
                            + store.dialect().forUpdate())) {
                statement.setInt(1, countryId);
                statement.setString(2, invitee.toString());
                try (var result = statement.executeQuery()) {
                    if (!result.next()) return AcceptResult.NOT_FOUND;
                    invitation = read(result);
                }
            }
            if (invitation.expired(now) || !active) {
                remove(countryId, invitee);
                return invitation.expired(now) ? AcceptResult.EXPIRED : AcceptResult.COUNTRY_NOT_FOUND;
            }
            boolean joined = NationalityRepository.insert(connection, store.dialect(), invitee, countryId);
            removeForInvitee(invitee);
            return joined ? AcceptResult.ACCEPTED : AcceptResult.ALREADY_MEMBER;
        });
    }

    public List<CountryInvitation> forInvitee(UUID invitee) throws SQLException {
        Objects.requireNonNull(invitee);
        return store.execute(connection -> {
            var rows = new ArrayList<CountryInvitation>();
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM country_invitations WHERE invitee_uuid = ? ORDER BY country_id")) {
                statement.setString(1, invitee.toString());
                try (var result = statement.executeQuery()) {
                    while (result.next()) rows.add(read(result));
                }
            }
            return rows;
        });
    }

    public List<CountryInvitation> forCountry(int countryId) throws SQLException {
        return store.execute(connection -> {
            var rows = new ArrayList<CountryInvitation>();
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM country_invitations WHERE country_id = ? ORDER BY invitee_uuid")) {
                statement.setInt(1, countryId);
                try (var result = statement.executeQuery()) {
                    while (result.next()) rows.add(read(result));
                }
            }
            return rows;
        });
    }

    public boolean remove(int countryId, UUID invitee) throws SQLException {
        Objects.requireNonNull(invitee);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM country_invitations WHERE country_id = ? AND invitee_uuid = ?")) {
                statement.setInt(1, countryId);
                statement.setString(2, invitee.toString());
                return statement.executeUpdate() > 0;
            }
        });
    }

    public int removeForInvitee(UUID invitee) throws SQLException {
        Objects.requireNonNull(invitee);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM country_invitations WHERE invitee_uuid = ?")) {
                statement.setString(1, invitee.toString());
                return statement.executeUpdate();
            }
        });
    }

    public int purgeExpired(long now) throws SQLException {
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM country_invitations WHERE expires_at <= ?")) {
                statement.setLong(1, now);
                return statement.executeUpdate();
            }
        });
    }

    private static CountryInvitation read(ResultSet result) throws SQLException {
        return new CountryInvitation(
                result.getInt("country_id"),
                UUID.fromString(result.getString("invitee_uuid")),
                UUID.fromString(result.getString("inviter_uuid")),
                result.getLong("created_at"),
                result.getLong("expires_at"));
    }
}
