package jp.tyokore.kenkoku.infrastructure.country;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryInvitationRepositoryTest {
    @TempDir Path directory;

    @Test void savesFindsAndReplacesOneRowPerCountryAndInvitee() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).save(new Country(1, "建国", List.of()));
            var invitations = new CountryInvitationRepository(store);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();

            invitations.save(new CountryInvitation(1, invitee, inviter, 100, 200));
            assertEquals(inviter, invitations.find(1, invitee).orElseThrow().inviter());

            var otherInviter = UUID.randomUUID();
            invitations.save(new CountryInvitation(1, invitee, otherInviter, 300, 400));
            assertEquals(new CountryInvitation(1, invitee, otherInviter, 300, 400),
                    invitations.find(1, invitee).orElseThrow());
            assertEquals(1, invitations.forInvitee(invitee).size());
        }
    }

    @Test void listsRemovesAndPurgesExpiredRows() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.save(new Country(2, "隣国", List.of()));
            var invitations = new CountryInvitationRepository(store);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();
            invitations.save(new CountryInvitation(1, invitee, inviter, 100, 200));
            invitations.save(new CountryInvitation(2, invitee, inviter, 100, 1_000));

            assertEquals(2, invitations.forInvitee(invitee).size());
            assertEquals(1, invitations.forCountry(1).size());

            assertEquals(1, invitations.purgeExpired(500));
            assertEquals(List.of(2), invitations.forInvitee(invitee).stream()
                    .map(CountryInvitation::countryId).toList());

            assertTrue(invitations.remove(2, invitee));
            assertFalse(invitations.remove(2, invitee));
            assertTrue(invitations.find(2, invitee).isEmpty());

            invitations.save(new CountryInvitation(1, invitee, inviter, 100, 200));
            invitations.save(new CountryInvitation(2, invitee, inviter, 100, 200));
            assertEquals(2, invitations.removeForInvitee(invitee));
            assertEquals(0, invitations.removeForInvitee(invitee));
        }
    }

    @Test void survivesReopeningTheDatabase() throws Exception {
        var invitee = UUID.randomUUID();
        var inviter = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).save(new Country(1, "建国", List.of()));
            new CountryInvitationRepository(store).save(new CountryInvitation(1, invitee, inviter, 100, 200));
        }
        try (var store = JdbcStore.open(directory)) {
            assertEquals(inviter, new CountryInvitationRepository(store).find(1, invitee).orElseThrow().inviter());
        }
    }
}
