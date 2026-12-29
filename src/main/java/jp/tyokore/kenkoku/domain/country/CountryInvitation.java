package jp.tyokore.kenkoku.domain.country;

import java.util.Objects;
import java.util.UUID;

/** A pending invitation for one player to join one country. */
public record CountryInvitation(int countryId, UUID invitee, UUID inviter, long createdAt, long expiresAt) {
    public enum AcceptResult { ACCEPTED, NOT_FOUND, EXPIRED, COUNTRY_NOT_FOUND, ALREADY_MEMBER }

    public CountryInvitation {
        if (countryId <= 0) throw new IllegalArgumentException("Country ID must be positive");
        Objects.requireNonNull(invitee);
        Objects.requireNonNull(inviter);
        if (expiresAt <= createdAt) throw new IllegalArgumentException("Expiry must be after creation");
    }

    public boolean expired(long now) {
        return now >= expiresAt;
    }
}
