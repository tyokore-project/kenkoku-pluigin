package jp.tyokore.kenkoku.infrastructure.treasury;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TreasuryFareTest {
    @TempDir Path directory;
    private final UUID payer = UUID.randomUUID();

    private long balance(JdbcStore store, int country) throws SQLException {
        return store.execute(connection -> {
            try (var query = connection.prepareStatement(
                    "SELECT amount FROM treasury_balances WHERE org_id = ? AND currency = 'G'")) {
                query.setString(1, Integer.toString(country));
                try (var rows = query.executeQuery()) {
                    return rows.next() ? rows.getLong(1) : 0;
                }
            }
        });
    }

    @Test void receiveFareAddsToCountryTreasuryForNonMembersAndRecordsFareHistory() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).create(1, "青空国");
            var treasurer = UUID.randomUUID();
            new NationalityRepository(store).assign(treasurer, 1);
            var treasury = new TreasuryRepository(store);

            boolean autoCommit = store.transaction(connection -> {
                assertFalse(connection.getAutoCommit());
                treasury.receiveFare(connection, payer, 1, 50);
                return connection.getAutoCommit();
            });
            assertFalse(autoCommit);

            assertEquals(50, balance(store, 1));
            assertEquals(50, treasury.balance(treasurer, "1"));
            List<Treasury.Entry> entries = treasury.history(treasurer, "1");
            assertEquals(1, entries.size());
            assertEquals(Action.FARE, entries.getFirst().action());
            assertEquals(payer, entries.getFirst().actor());
            assertEquals(50, entries.getFirst().amount());
            assertEquals("G", entries.getFirst().currency());
            assertEquals("1", entries.getFirst().org());
            assertEquals(Action.FARE, treasury.investigate(payer, "1").getFirst().action());
        }
    }

    @Test void receiveFareRejectsInvalidInputMissingCountryAndOverflow() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var countries = new CountryRepository(store);
            countries.create(1, "青空国");
            countries.create(2, "旧国");
            countries.delete(2);
            var treasury = new TreasuryRepository(store);
            store.execute(connection -> {
                try (var update = connection.prepareStatement(
                        "INSERT INTO treasury_balances (org_id, currency, amount) VALUES ('1', 'G', ?)")) {
                    update.setLong(1, Long.MAX_VALUE);
                    update.executeUpdate();
                }
                return null;
            });

            assertThrows(IllegalArgumentException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, 0, 1); return null; }));
            assertThrows(IllegalArgumentException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, -1, 1); return null; }));
            assertThrows(IllegalArgumentException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, 3, 1); return null; }));
            assertThrows(IllegalArgumentException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, 2, 1); return null; }));
            for (long amount : new long[]{0, -1}) {
                assertThrows(IllegalArgumentException.class,
                        () -> store.transaction(c -> { treasury.receiveFare(c, payer, 1, amount); return null; }));
            }
            assertThrows(IllegalArgumentException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, 1, 1); return null; }));

            assertEquals(Long.MAX_VALUE, balance(store, 1));
            assertEquals(0, balance(store, 2));
            assertEquals(0, treasury.investigate(payer, "1").size());
        }
    }

    @Test void failedHistoryOrParentAbortLeavesNoBalanceOrHistory() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).create(1, "青空国");
            var treasury = new TreasuryRepository(store);
            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("""
                        CREATE TRIGGER reject_fare_history BEFORE INSERT ON treasury_history
                        BEGIN SELECT RAISE(ABORT, 'history unavailable'); END
                        """);
                }
                return null;
            });
            assertThrows(SQLException.class,
                    () -> store.transaction(c -> { treasury.receiveFare(c, payer, 1, 10); return null; }));
            assertEquals(0, balance(store, 1));
            assertEquals(0, treasury.investigate(payer, "1").size());

            store.execute(connection -> {
                try (var sql = connection.createStatement()) {
                    sql.executeUpdate("DROP TRIGGER reject_fare_history");
                }
                return null;
            });
            assertThrows(SQLException.class, () -> store.transaction(connection -> {
                treasury.receiveFare(connection, payer, 1, 10);
                throw new SQLException("parent abort");
            }));
            assertEquals(0, balance(store, 1));
            assertEquals(0, treasury.investigate(payer, "1").size());
        }
    }

    @Test void transferRefusesFareAction() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).create(1, "青空国");
            var treasury = new TreasuryRepository(store);
            assertThrows(IllegalArgumentException.class, () -> treasury.transfer(payer, "1", 10, Action.FARE));
            assertEquals(0, balance(store, 1));
            assertEquals(0, treasury.investigate(payer, "1").size());
        }
    }

    @Test void failedHistoryAndOverflowUndoThePayerDebit() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            new CountryRepository(store).create(1, "国");
            var points = new jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository(store);
            var point = new jp.tyokore.kenkoku.domain.point.TeleportPoint(
                    "港", "world", "minecraft:overworld", 0, 0, 0, 0, 0, 1, 50);
            points.save(1, point);
            var wallet = new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(store);
            wallet.set(payer, 200);
            store.execute(c -> c.createStatement().executeUpdate(
                    "CREATE TRIGGER fail_fare BEFORE INSERT ON treasury_history BEGIN SELECT RAISE(ABORT,'test'); END"));
            assertThrows(SQLException.class, () -> wallet.settleFare(payer, point, 150, 50));
            assertEquals(0, balance(store, 1));
            assertEquals(200, wallet.get(payer));
            store.execute(c -> c.createStatement().executeUpdate(
                    "INSERT INTO treasury_balances VALUES ('1','G',9223372036854775807)"));
            assertThrows(IllegalArgumentException.class, () -> wallet.settleFare(payer, point, 150, 50));
            assertEquals(Long.MAX_VALUE, balance(store, 1));
            assertEquals(200, wallet.get(payer));
        }
    }
}
