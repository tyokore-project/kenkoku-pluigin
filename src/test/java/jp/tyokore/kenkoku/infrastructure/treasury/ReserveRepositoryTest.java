package jp.tyokore.kenkoku.infrastructure.treasury;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ReserveRepositoryTest {
    @TempDir Path directory;
    private final UUID king = UUID.randomUUID();
    private final UUID member = UUID.randomUUID();
    private final UUID outsider = UUID.randomUUID();

    private void createReserves(JdbcStore store) throws SQLException {
        new NationalityRepository(store);
        new OrganizationRepository(store);
        new BalanceRepository(store).set(member, 200);
        store.execute(connection -> {
            ReserveRepository.create(connection);
            return null;
        });
    }

    private String country(JdbcStore store) throws SQLException {
        new CountryRepository(store).create(1, "青空国");
        new CountryRepository(store).addKing(1, king, false);
        new NationalityRepository(store).assign(member, 1);
        new BalanceRepository(store).set(king, 200);
        return "1";
    }

    @Test void depositWithdrawAndHistoryMoveGoldBetweenTreasuryAndSharedReserve() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            createReserves(store);
            String id = country(store);
            var treasury = new TreasuryRepository(store);
            var reserves = new ReserveRepository(store);
            treasury.transfer(member, id, 100, Action.DEPOSIT);

            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(member, id));
            assertEquals(new Exchange.Reserve(60, 0), reserves.transfer(member, id, 60, true));
            assertEquals(40, treasury.balance(king, id));
            assertEquals(new Exchange.Reserve(60, 0), reserves.reserve(member, id));

            // Collateral shared across every currency is locked in the caller's transaction.
            adjust(store, id, 30, true);
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 31, false));
            assertEquals(new Exchange.Reserve(30, 30), reserves.transfer(king, id, 30, false));
            assertEquals(70, treasury.balance(king, id));
            assertEquals(new Exchange.Reserve(30, 30), reserves.reserve(king, "01"));

            var entries = treasury.history(member, id);
            assertEquals(3, entries.size());
            assertTrue(entries.stream().anyMatch(e -> e.action() == Action.RES_DEP && e.amount() == 60 && e.actor().equals(member)));
            assertTrue(entries.stream().anyMatch(e -> e.action() == Action.RES_WD && e.amount() == 30 && e.actor().equals(king)));
        }
    }

    @Test void independentOrganizationUsesTheSameRulesWithHostAuthority() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            createReserves(store);
            var orgs = new OrganizationRepository(store);
            UUID org = orgs.create(king, "同盟");
            orgs.change(org, king, Change.ADD, member);
            String id = org.toString();
            var treasury = new TreasuryRepository(store);
            var reserves = new ReserveRepository(store);
            treasury.transfer(member, id, 50, Action.DEPOSIT);

            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(member, id));

            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(outsider, id, 10, true));
            assertEquals(new Exchange.Reserve(50, 0), reserves.transfer(member, id, 50, true));
            assertEquals(0, treasury.balance(king, id));
            assertEquals(new Exchange.Reserve(0, 0), reserves.transfer(king, id, 50, false));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 1, false));
            orgs.change(org, king, Change.PROMOTE, member);
            assertEquals(new Exchange.Reserve(10, 0), reserves.transfer(member, id, 10, true));
            orgs.change(org, member, Change.LEAVE, member);
            assertThrows(IllegalArgumentException.class, () -> reserves.reserve(member, id));
        }
    }

    @Test void onlyManagersCanWithdrawReserves() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            createReserves(store);
            String id = country(store);
            var treasury = new TreasuryRepository(store);
            var reserves = new ReserveRepository(store);
            treasury.transfer(member, id, 40, Action.DEPOSIT);

            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(member, id));
            assertThrows(IllegalArgumentException.class, () -> reserves.reserve(outsider, id));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(member, id, 10, false));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(outsider, id, 10, true));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, "2", 10, true));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, UUID.randomUUID().toString(), 10, true));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 0, true));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, -1, false));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 41, true));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 1, false));
            assertEquals(40, treasury.balance(king, id));
            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(king, id));
        }
    }

    @Test void adjustLocksAndReleasesCollateralWithoutChangingDeposits() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            createReserves(store);
            String id = country(store);
            var treasury = new TreasuryRepository(store);
            var reserves = new ReserveRepository(store);
            treasury.transfer(member, id, 100, Action.DEPOSIT);

            assertThrows(IllegalArgumentException.class, () -> adjust(store, id, 1, true));
            assertThrows(IllegalArgumentException.class, () -> adjust(store, id, 0, true));
            assertThrows(IllegalArgumentException.class, () -> adjust(store, id, -1, false));
            assertThrows(IllegalArgumentException.class, () -> adjust(store, "2", 1, true));
            assertDoesNotThrow(() -> adjust(store, id, 50, false));
            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(king, id));

            reserves.transfer(king, id, 100, true);
            adjust(store, id, 60, true);
            assertThrows(IllegalArgumentException.class, () -> adjust(store, id, 41, true));
            adjust(store, id, 70, false); // capped at locked=60
            assertEquals(new Exchange.Reserve(100, 0), reserves.reserve(king, id));
            adjust(store, id, 40, true);
            adjust(store, id, 25, false);
            assertEquals(new Exchange.Reserve(100, 15), reserves.reserve(king, id));
            assertThrows(IllegalArgumentException.class, () -> reserves.transfer(king, id, 86, false));
            assertEquals(new Exchange.Reserve(15, 15), reserves.transfer(king, id, 85, false));
            assertEquals(85, treasury.balance(king, id));
        }
    }

    @Test void failedHistoryRollsBackBothStores() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            createReserves(store);
            String id = country(store);
            var treasury = new TreasuryRepository(store);
            var reserves = new ReserveRepository(store);
            treasury.transfer(member, id, 100, Action.DEPOSIT);
            store.execute(connection -> {
                try (var stmt = connection.createStatement()) {
                    stmt.executeUpdate("""
                            CREATE TRIGGER reject_reserve_history BEFORE INSERT ON treasury_history
                            BEGIN SELECT RAISE(ABORT, 'history unavailable'); END
                            """);
                }
                return null;
            });
            assertThrows(SQLException.class, () -> reserves.transfer(king, id, 10, true));
            assertEquals(100, treasury.balance(king, id));
            assertEquals(new Exchange.Reserve(0, 0), reserves.reserve(king, id));
            assertEquals(1, treasury.history(king, id).size());
        }
    }

    @Test void competingWithdrawalsCannotSpendTheSameReserveFunds() throws Exception {
        try (var first = JdbcStore.open(directory); var second = JdbcStore.open(directory);
                var pool = Executors.newFixedThreadPool(2)) {
            createReserves(first);
            String id = country(first);
            var treasury = new TreasuryRepository(first);
            treasury.transfer(member, id, 100, Action.DEPOSIT);
            new ReserveRepository(first).transfer(king, id, 100, true);
            var start = new CountDownLatch(1);
            var one = pool.submit(() -> withdraw(first, king, id, 80, start));
            var two = pool.submit(() -> withdraw(second, king, id, 80, start));
            start.countDown();
            assertNotEquals(one.get(), two.get());
            assertEquals(new Exchange.Reserve(20, 0), new ReserveRepository(first).reserve(king, id));
            assertEquals(80, treasury.balance(king, id));
        }
    }

    @Test void historyReadsReserveDirectionsWithinEightCharacters() throws Exception {
        try (var connection = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:")) {
            TreasurySchema.create(connection);
            for (Action action : List.of(Action.RES_DEP, Action.RES_WD)) {
                assertTrue(action.name().length() <= 8);
                try (var insert = connection.prepareStatement(
                        "INSERT INTO treasury_history VALUES ('1', 'G', ?, 1000, 25, ?, ?)")) {
                    insert.setString(1, king.toString());
                    insert.setString(2, action.name());
                    insert.setString(3, UUID.randomUUID().toString());
                    insert.executeUpdate();
                }
            }
            var entries = TreasuryHistory.recent(connection, "1", 20_000L);
            assertEquals(java.util.Set.of(Action.RES_WD, Action.RES_DEP), entries.stream().map(Treasury.Entry::action).collect(java.util.stream.Collectors.toSet()));
        }
    }


    private void adjust(JdbcStore store, String org, long gold, boolean lock) throws Exception {
        store.transaction(connection -> {
            ReserveRepository.adjust(connection, store.dialect(), org, gold, lock);
            return null;
        });
    }

    private boolean withdraw(JdbcStore store, UUID actor, String id, long amount, CountDownLatch start) throws Exception {
        start.await();
        try {
            new ReserveRepository(store).transfer(actor, id, amount, false);
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        } catch (SQLException conflict) {
            if (!conflict.getMessage().contains("SQLITE_BUSY")) throw conflict;
            return false;
        }
    }
}
