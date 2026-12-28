package jp.tyokore.kenkoku.infrastructure.treasury;

import java.nio.file.Path;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TreasuryAccessTest {
    @Test void checksCurrentMembershipAndAuthorityInTheCallerTransaction(@TempDir Path dir) throws Exception {
        try (var store = JdbcStore.open(dir)) {
            var countries = new CountryRepository(store);
            var nationals = new NationalityRepository(store);
            var orgs = new OrganizationRepository(store);
            UUID host = UUID.randomUUID();
            UUID member = UUID.randomUUID();
            countries.create(1, "TestCountry");
            countries.addKing(1, host, false);
            nationals.assign(member, 1);
            UUID org = orgs.create(host, "TestOrg");
            orgs.change(org, host, Change.ADD, member);
            for (String id : new String[]{"1", org.toString()}) {
                for (var action : Action.values()) {
                    assertEquals(id, require(store, host, id, action));
                    assertThrows(IllegalArgumentException.class, () -> require(store, UUID.randomUUID(), id, action));
                }
                assertEquals(id, require(store, member, id, Action.BALANCE));
                assertEquals(id, require(store, member, id, Action.DEPOSIT));
                assertThrows(IllegalArgumentException.class, () -> require(store, member, id, Action.WITHDRAW));
            }
            assertEquals("1", require(store, member, "01", Action.HISTORY));
            String id = org.toString();
            assertEquals(id, require(store, member, id, Action.HISTORY));
            orgs.change(org, host, Change.PROMOTE, member);
            assertEquals(id, require(store, member, id, Action.WITHDRAW));
            orgs.change(org, member, Change.RESIGN, member);
            assertThrows(IllegalArgumentException.class, () -> require(store, member, id, Action.WITHDRAW));
            assertEquals(id, require(store, member, id, Action.HISTORY));
            orgs.change(org, member, Change.LEAVE, member);
            assertThrows(IllegalArgumentException.class, () -> require(store, member, id, Action.HISTORY));
            assertThrows(IllegalArgumentException.class, () -> require(store, member, id, Action.DEPOSIT));
            for (String invalid : new String[]{"", "0", "-1", "2", "1-1-1-1-1", UUID.randomUUID().toString()}) {
                assertThrows(IllegalArgumentException.class, () -> require(store, host, invalid, Action.BALANCE));
            }
        }
    }

    private String require(JdbcStore store, UUID actor, String id, Action action) throws Exception {
        return store.transaction(connection -> {
            String result = TreasuryAccess.require(connection, store.dialect(), actor, id, action);
            assertFalse(connection.getAutoCommit());
            return result;
        });
    }
}
