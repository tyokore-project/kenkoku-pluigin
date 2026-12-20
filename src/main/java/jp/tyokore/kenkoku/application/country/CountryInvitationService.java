package jp.tyokore.kenkoku.application.country;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;

/** Coordinates country invitations; storage and SQL stay in the repositories. */
public final class CountryInvitationService {
    /** Default lifetime of an invitation: seven days. */
    public static final long DEFAULT_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000;

    public enum InviteResult { INVITED, COUNTRY_NOT_FOUND, ALREADY_MEMBER }

    public enum AcceptResult { ACCEPTED, NOT_FOUND, EXPIRED, COUNTRY_NOT_FOUND, ALREADY_MEMBER }

    private final CountryInvitationRepository invitations;
    private final NationalityRepository nationalities;
    private final CountryRepository countries;

    public CountryInvitationService(CountryInvitationRepository invitations,
            NationalityRepository nationalities, CountryRepository countries) {
        this.invitations = Objects.requireNonNull(invitations);
        this.nationalities = Objects.requireNonNull(nationalities);
        this.countries = Objects.requireNonNull(countries);
    }

    public InviteResult invite(int countryId, UUID invitee, UUID inviter, long now) throws SQLException {
        Objects.requireNonNull(invitee);
        Objects.requireNonNull(inviter);
        if (countries.find(countryId).isEmpty()) return InviteResult.COUNTRY_NOT_FOUND;
        if (nationalities.countryOf(invitee).isPresent()) return InviteResult.ALREADY_MEMBER;
        invitations.save(new CountryInvitation(countryId, invitee, inviter, now, now + DEFAULT_TTL_MILLIS));
        return InviteResult.INVITED;
    }

    public AcceptResult accept(UUID invitee, int countryId, long now) throws SQLException {
        Objects.requireNonNull(invitee);
        var invitation = invitations.find(countryId, invitee);
        if (invitation.isEmpty()) return AcceptResult.NOT_FOUND;
        if (invitation.get().expired(now)) {
            invitations.remove(countryId, invitee);
            return AcceptResult.EXPIRED;
        }
        if (countries.find(countryId).isEmpty()) {
            invitations.remove(countryId, invitee);
            return AcceptResult.COUNTRY_NOT_FOUND;
        }
        if (nationalities.countryOf(invitee).isPresent()) {
            invitations.removeForInvitee(invitee);
            return AcceptResult.ALREADY_MEMBER;
        }
        try {
            nationalities.assign(invitee, countryId);
        } catch (IllegalArgumentException e) {
            // assign() also rejects a country deleted meanwhile, so check before blaming membership.
            if (countries.find(countryId).isPresent()) {
                invitations.removeForInvitee(invitee);
                return AcceptResult.ALREADY_MEMBER;
            }
            invitations.remove(countryId, invitee);
            return AcceptResult.COUNTRY_NOT_FOUND;
        }
        invitations.removeForInvitee(invitee);
        return AcceptResult.ACCEPTED;
    }

    public boolean deny(UUID invitee, int countryId) throws SQLException {
        Objects.requireNonNull(invitee);
        return invitations.remove(countryId, invitee);
    }

    public List<CountryInvitation> pending(UUID invitee, long now) throws SQLException {
        Objects.requireNonNull(invitee);
        return invitations.forInvitee(invitee).stream().filter(invitation -> !invitation.expired(now)).toList();
    }

    public List<CountryInvitation> pendingForCountry(int countryId, long now) throws SQLException {
        return invitations.forCountry(countryId).stream().filter(invitation -> !invitation.expired(now)).toList();
    }

    /** Deletes expired invitations; called at startup and periodically. */
    public int purgeExpired(long now) throws SQLException {
        return invitations.purgeExpired(now);
    }
}
