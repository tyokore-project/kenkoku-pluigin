package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.JDBC;
import static jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

class TreasuryTransactionTest {
    @TempDir Path directory;
    private final UUID actor = UUID.randomUUID();

    private String setup(JdbcStore store) throws Exception {
        new BalanceRepository(store).set(actor, 100);
        return new OrganizationRepository(store).create(actor, "Team").toString();
    }

    @Test void oldPersonalBalancesStaySeparateAndMigrationPreservesTreasuryHistory() throws Exception {
        try (var old = JdbcStore.open(directory.resolve("old"));
                var upgraded = JdbcStore.open(directory.resolve("upgraded"));
                var target = JdbcStore.open(directory.resolve("target"))) {
            new BalanceRepository(old).set(actor, 100);
            var balances = new BalanceRepository(upgraded);
            var orgs = new OrganizationRepository(upgraded);
            assertTrue(DatabaseMigrator.copy(old, upgraded).skippedTables().isEmpty());
            String org = orgs.create(actor, "Team").toString();
            var treasury = new TreasuryRepository(upgraded);
            assertEquals(100, balances.get(actor));
            assertEquals(0, treasury.balance(actor, org));
            treasury.transfer(actor, org, 20, DEPOSIT);
            assertEquals(1, treasury.investigate(actor, org).size());
            new OrganizationRepository(target);
            var copied = new BalanceRepository(target);
            assertTrue(DatabaseMigrator.copy(upgraded, target).skippedTables().isEmpty());
            var migrated = new TreasuryRepository(target);
            target.execute(connection -> {
                try (var sql = connection.createStatement();
                        var rows = sql.executeQuery("SELECT viewer_uuid, org_id FROM treasury_history_access")) {
                    assertTrue(rows.next());
                    assertEquals(actor.toString(), rows.getString(1));
                    assertEquals(org, rows.getString(2));
                    assertFalse(rows.next());
                }
                return null;
            });
            assertEquals(80, copied.get(actor));
            assertEquals(20, migrated.balance(actor, org));
            assertEquals(treasury.history(actor, org), migrated.history(actor, org));
        }
    }

    @Test void rejectsInvalidAmountsAndRollsBackBothBalancesWhenHistoryFails() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            String id = setup(store);
            var treasury = new TreasuryRepository(store);
            var balances = new BalanceRepository(store);
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(actor, id, 0, DEPOSIT));
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(actor, id, -1, WITHDRAW));
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(actor, id, 1, BALANCE));
            balances.set(actor, Long.MAX_VALUE);
            treasury.transfer(actor, id, Long.MAX_VALUE, DEPOSIT);
            balances.set(actor, Long.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(actor, id, 1, DEPOSIT));
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(actor, id, 1, WITHDRAW));
            balances.set(actor, 0);
            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("""
                        CREATE TRIGGER reject_history BEFORE INSERT ON treasury_history
                        BEGIN SELECT RAISE(ABORT, 'history unavailable'); END
                        """);
                }
                return null;
            });
            assertThrows(SQLException.class, () -> treasury.transfer(actor, id, 10, WITHDRAW));
            assertEquals(0, balances.get(actor));
            assertEquals(Long.MAX_VALUE, treasury.balance(actor, id));
            assertEquals(1, treasury.history(actor, id).size());
        }
    }

    @Test void failedAccessPurgeRollsBackBothHistoryDeletes() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            String id = setup(store);
            var treasury = new TreasuryRepository(store);
            treasury.transfer(actor, id, 10, DEPOSIT);
            treasury.investigate(actor, id);
            long later = System.currentTimeMillis() + java.time.Duration.ofDays(181).toMillis();
            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("""
                        CREATE TRIGGER reject_purge BEFORE DELETE ON treasury_history_access
                        BEGIN SELECT RAISE(ABORT, 'cannot delete access records'); END
                        """);
                }
                return null;
            });
            assertThrows(SQLException.class, () -> treasury.purgeExpiredHistory(later));
            assertEquals(1, treasury.history(actor, id).size());
            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("DROP TRIGGER reject_purge");
                }
                return null;
            });
            assertEquals(2, treasury.purgeExpiredHistory(later));
            assertEquals(0, treasury.purgeExpiredHistory(later));
            assertEquals(10, treasury.balance(actor, id));
            assertEquals(90, new BalanceRepository(store).get(actor));
        }
    }

    @Test void failedAuditDoesNotReturnHistoryOrChangeBalances() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            String id = setup(store);
            var treasury = new TreasuryRepository(store);
            treasury.transfer(actor, id, 10, DEPOSIT);
            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("""
                        CREATE TRIGGER reject_audit BEFORE INSERT ON treasury_history_access
                        BEGIN SELECT RAISE(ABORT, 'audit unavailable'); END
                        """);
                }
                return null;
            });
            assertThrows(SQLException.class, () -> treasury.investigate(UUID.randomUUID(), id));
            assertEquals(10, treasury.balance(actor, id));
            assertEquals(1, treasury.history(actor, id).size());
        }
    }

    @Test void debtInAnotherCurrencyBlocksDisbandEvenAfterPreview() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            UUID id = UUID.fromString(setup(store));
            var orgs = new OrganizationRepository(store);
            orgs.disband(id, actor, false);
            store.execute(connection -> {
                try (var sql = connection.prepareStatement("INSERT INTO treasury_balances VALUES (?, 'OTHER', -1)")) {
                    sql.setString(1, id.toString());
                    sql.executeUpdate();
                }
                return null;
            });
            assertThrows(IllegalArgumentException.class, () -> orgs.disband(id, actor, true));
            assertEquals(1, orgs.memberships(actor).size());
        }
    }

    @Test void lostCommitAcknowledgementClosesStoreAndDoesNotReplay() throws Exception {
        Connection actual = new JDBC().connect("jdbc:sqlite:" + directory.resolve("kenkoku.db"), new Properties());
        Connection boundary = mock(Connection.class, delegatesTo(actual));
        String id;
        try (var store = new JdbcStore(boundary, SqlDialect.SQLITE)) {
            id = setup(store);
            doAnswer(call -> {
                actual.commit();
                throw new SQLException("ack lost");
            }).when(boundary).commit();
            var treasury = new TreasuryRepository(store);
            assertThrows(JdbcStore.UncertainTransactionException.class, () -> treasury.transfer(actor, id, 30, DEPOSIT));
            assertThrows(SQLException.class, () -> treasury.transfer(actor, id, 30, DEPOSIT));
        }
        try (var reopened = JdbcStore.open(directory)) {
            var treasury = new TreasuryRepository(reopened);
            assertEquals(70, new BalanceRepository(reopened).get(actor));
            assertEquals(30, treasury.balance(actor, id));
            assertEquals(1, treasury.history(actor, id).size());
        }
    }

    @Test void competingWithdrawalsCannotSpendTheSameFunds() throws Exception {
        try (var first = JdbcStore.open(directory); var second = JdbcStore.open(directory);
                var pool = Executors.newFixedThreadPool(2)) {
            String id = setup(first);
            var treasury = new TreasuryRepository(first);
            treasury.transfer(actor, id, 100, DEPOSIT);
            var start = new CountDownLatch(1);
            var one = pool.submit(() -> withdraw(first, id, start));
            var two = pool.submit(() -> withdraw(second, id, start));
            start.countDown();
            assertNotEquals(one.get(), two.get());
            assertEquals(80, new BalanceRepository(first).get(actor));
            assertEquals(20, treasury.balance(actor, id));
            assertEquals(2, treasury.history(actor, id).size());
        }
    }

    private boolean withdraw(JdbcStore store, String id, CountDownLatch start) throws Exception {
        start.await();
        try {
            new TreasuryRepository(store).transfer(actor, id, 80, WITHDRAW);
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        } catch (SQLException conflict) {
            if (!conflict.getMessage().contains("SQLITE_BUSY")) throw conflict;
            return false;
        }
    }
}
