package jp.tyokore.kenkoku.application.country;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.country.CountryInvitation.AcceptResult;
import jp.tyokore.kenkoku.application.country.CountryInvitationService.InviteResult;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CountryInvitationServiceTest {
    @TempDir Path directory;

    @Test void failedInvitationCleanupRollsBackMembership() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var members = new NationalityRepository(store);
            var service = service(store, members, countries);
            var player = UUID.randomUUID();
            service.invite(1, player, UUID.randomUUID(), 100);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE TRIGGER fail_cleanup BEFORE DELETE ON country_invitations "
                            + "BEGIN SELECT RAISE(ABORT, 'cleanup failed'); END");
                }
                return null;
            });
            assertThrows(java.sql.SQLException.class, () -> service.accept(player, 1, 150));
            assertTrue(members.countryOf(player).isEmpty());
            assertEquals(1, service.pending(player, 150).size());
        }
    }

    @Test void inviteValidatesTheCountryAndMembership() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var nationalities = new NationalityRepository(store);
            var service = service(store, nationalities, countries);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();

            assertEquals(InviteResult.COUNTRY_NOT_FOUND, service.invite(2, invitee, inviter, 100));
            assertEquals(InviteResult.INVITED, service.invite(1, invitee, inviter, 100));
            nationalities.assign(invitee, 1);
            assertEquals(InviteResult.ALREADY_MEMBER, service.invite(1, invitee, inviter, 100));
        }
    }

    @Test void acceptAssignsTheCountryAndClearsEveryInvitation() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.save(new Country(2, "隣国", List.of()));
            var nationalities = new NationalityRepository(store);
            var service = service(store, nationalities, countries);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();
            service.invite(1, invitee, inviter, 100);
            service.invite(2, invitee, inviter, 100);

            assertEquals(AcceptResult.ACCEPTED, service.accept(invitee, 1, 150));
            assertEquals(OptionalInt.of(1), nationalities.countryOf(invitee));
            assertTrue(service.pending(invitee, 150).isEmpty());
        }
    }

    @Test void acceptRejectsMissingExpiredDeletedAndAlreadyMemberInvitations() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.save(new Country(2, "隣国", List.of()));
            var nationalities = new NationalityRepository(store);
            var invitations = new CountryInvitationRepository(store);
            var service = new CountryInvitationService(invitations, nationalities, countries);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();

            assertEquals(AcceptResult.NOT_FOUND, service.accept(invitee, 1, 150));

            invitations.save(new CountryInvitation(1, invitee, inviter, 100, 200));
            assertEquals(AcceptResult.EXPIRED, service.accept(invitee, 1, 200));
            assertTrue(invitations.find(1, invitee).isEmpty());

            service.invite(1, invitee, inviter, 100);
            countries.delete(1);
            assertEquals(AcceptResult.COUNTRY_NOT_FOUND, service.accept(invitee, 1, 150));

            service.invite(2, invitee, inviter, 100);
            nationalities.assign(invitee, 2);
            assertEquals(AcceptResult.ALREADY_MEMBER, service.accept(invitee, 2, 150));
            assertTrue(service.pending(invitee, 150).isEmpty());
        }
    }

    @Test void denyRemovesOnlyThatInvitation() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            countries.save(new Country(2, "隣国", List.of()));
            var service = service(store, new NationalityRepository(store), countries);
            var invitee = UUID.randomUUID();
            var inviter = UUID.randomUUID();
            service.invite(1, invitee, inviter, 100);
            service.invite(2, invitee, inviter, 100);

            assertTrue(service.deny(invitee, 1));
            assertFalse(service.deny(invitee, 1));
            assertEquals(List.of(2), service.pending(invitee, 150).stream()
                    .map(CountryInvitation::countryId).toList());
        }
    }

    @Test void purgesExpiredInvitations() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var invitations = new CountryInvitationRepository(store);
            var invitee = UUID.randomUUID();
            invitations.save(new CountryInvitation(1, invitee, UUID.randomUUID(), 100, 200));
            var service = new CountryInvitationService(invitations, new NationalityRepository(store), countries);

            assertEquals(1, service.purgeExpired(200));
            assertTrue(invitations.find(1, invitee).isEmpty());
        }
    }

    @Test void invitationsUseTheDefaultTtl() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var invitations = new CountryInvitationRepository(store);
            var service = new CountryInvitationService(invitations, new NationalityRepository(store), countries);
            var invitee = UUID.randomUUID();

            service.invite(1, invitee, UUID.randomUUID(), 100);

            var saved = invitations.find(1, invitee).orElseThrow();
            assertEquals(CountryInvitationService.DEFAULT_TTL_MILLIS, saved.expiresAt() - saved.createdAt());
        }
    }

    @Test void listingsHideExpiredInvitations() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of()));
            var invitations = new CountryInvitationRepository(store);
            var invitee = UUID.randomUUID();
            invitations.save(new CountryInvitation(1, invitee, UUID.randomUUID(), 100, 200));
            var service = new CountryInvitationService(invitations, new NationalityRepository(store), countries);

            assertTrue(service.pending(invitee, 200).isEmpty());
            assertEquals(1, service.pendingForCountry(1, 199).size());
        }
    }

    private static CountryInvitationService service(JdbcStore store, NationalityRepository nationalities,
            CountryRepository countries) throws Exception {
        return new CountryInvitationService(new CountryInvitationRepository(store), nationalities, countries);
    }
}
