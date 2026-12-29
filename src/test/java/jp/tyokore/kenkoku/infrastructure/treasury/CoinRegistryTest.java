package jp.tyokore.kenkoku.infrastructure.treasury;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CoinRegistryTest {
    @TempDir Path directory;

    private record Stored(String id, String org, String name, String unit, long gold, long units,
            long proposedGold, long proposedUnits, String proposer, int deleted) {
        Exchange.Coin coin() {
            return new Exchange.Coin(id, org, name, unit, gold, units, proposedGold, proposedUnits, 0);
        }
    }

    private record Fixture(JdbcStore store, CoinRegistry registry, UUID king, UUID member,
            UUID host, UUID hostMember, UUID independent) implements AutoCloseable {
        @Override public void close() throws Exception { store.close(); }
    }

    private Fixture open() throws Exception {
        var store = JdbcStore.open(directory);
        var countries = new CountryRepository(store);
        var nationalities = new NationalityRepository(store);
        countries.create(1, "青空国");
        UUID king = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        countries.addKing(1, king, false);
        nationalities.assign(member, 1);
        var orgs = new OrganizationRepository(store);
        UUID host = UUID.randomUUID();
        UUID hostMember = UUID.randomUUID();
        UUID independent = orgs.create(host, "独立商会");
        orgs.change(independent, host, Change.ADD, hostMember);
        var registry = new CoinRegistry(store, "共通金貨", "CMN");
        return new Fixture(store, registry, king, member, host, hostMember, independent);
    }

    private Stored stored(JdbcStore store, String id) throws SQLException {
        return store.execute(connection -> {
            try (var query = connection.prepareStatement("""
                    SELECT id, org_id, name, unit, gold, units, proposed_gold, proposed_units, proposer, deleted
                    FROM currencies WHERE id = ?
                    """)) {
                query.setString(1, id);
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    return new Stored(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                            rows.getLong(5), rows.getLong(6), rows.getLong(7), rows.getLong(8),
                            rows.getString(9), rows.getInt(10));
                }
            }
        });
    }

    private Stored storedByOrg(JdbcStore store, String org) throws SQLException {
        return store.execute(connection -> {
            try (var query = connection.prepareStatement("""
                    SELECT id, org_id, name, unit, gold, units, proposed_gold, proposed_units, proposer, deleted
                    FROM currencies WHERE org_id = ?
                    """)) {
                query.setString(1, org);
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    return new Stored(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4),
                            rows.getLong(5), rows.getLong(6), rows.getLong(7), rows.getLong(8),
                            rows.getString(9), rows.getInt(10));
                }
            }
        });
    }

    private int currencyCount(JdbcStore store) throws SQLException {
        return store.execute(connection -> {
            try (var rows = connection.createStatement().executeQuery("SELECT COUNT(*) FROM currencies")) {
                rows.next();
                return rows.getInt(1);
            }
        });
    }

    @Test void constructorCreatesCommonCoinOnceAndIssuerTable() throws Exception {
        try (var fixture = open()) {
            Stored common = stored(fixture.store(), "G");
            assertNull(common.org());
            assertEquals("共通金貨", common.name());
            assertEquals("CMN", common.unit());
            assertEquals(1, common.gold());
            assertEquals(1, common.units());
            assertEquals(0, common.proposedGold());
            assertEquals(0, common.proposedUnits());
            assertNull(common.proposer());
            assertEquals(0, common.deleted());
            assertEquals(1, currencyCount(fixture.store()));
            new CoinRegistry(fixture.store(), "共通金貨", "CMN");
            assertEquals(1, currencyCount(fixture.store()));
            assertEquals(0, fixture.store().execute(connection -> {
                try (var rows = connection.createStatement()
                        .executeQuery("SELECT COUNT(*) FROM currency_issuers")) {
                    rows.next();
                    return rows.getInt(1);
                }
            }).intValue());
        }
    }

    @Test void kingAndHostCreateCoinsAndIssuerRowsAreRegistered() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            Stored countryCoin = storedByOrg(fixture.store(), "1");
            assertDoesNotThrow(() -> UUID.fromString(countryCoin.id()));
            assertEquals("青空貨", countryCoin.name());
            assertEquals("SKY", countryCoin.unit());
            assertEquals(0, countryCoin.gold());
            assertEquals(0, countryCoin.units());
            assertEquals(0, countryCoin.proposedGold());
            assertEquals(0, countryCoin.proposedUnits());
            assertNull(countryCoin.proposer());
            assertEquals(0, countryCoin.deleted());

            fixture.registry().create(fixture.host(), fixture.independent().toString(), "商会貨", "MER");
            assertEquals(fixture.independent().toString(),
                    storedByOrg(fixture.store(), fixture.independent().toString()).org());

            fixture.store().execute(connection -> {
                try (var query = connection.prepareStatement("SELECT COUNT(*) FROM currency_issuers WHERE org_id = ?")) {
                    query.setString(1, "1");
                    try (var rows = query.executeQuery()) {
                        rows.next();
                        assertEquals(1, rows.getInt(1));
                    }
                }
                try (var query = connection.prepareStatement("SELECT COUNT(*) FROM currency_issuers WHERE org_id = ?")) {
                    query.setString(1, fixture.independent().toString());
                    try (var rows = query.executeQuery()) {
                        rows.next();
                        assertEquals(1, rows.getInt(1));
                    }
                }
                return null;
            });

            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.member(), "1", "-member", "MEM"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.hostMember(), fixture.independent().toString(), "x", "y"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(UUID.randomUUID(), "1", "alone", "ALN"));
            assertEquals(3, currencyCount(fixture.store()));
        }
    }

    @Test void onlyNamesAreUniqueIgnoringCaseAcrossAllCurrencies() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "Alpha", "ALP");
            String org = fixture.independent().toString();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.host(), org, "alpha", "ZZZ"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.host(), org, "共通金貨", "ZZZ"));
            assertEquals(2, currencyCount(fixture.store()));

            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            fixture.registry().create(fixture.host(), org, "Beta", "cmn");
            Exchange.Coin other = storedByOrg(fixture.store(), org).coin();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().edit(fixture.host(), other, "ALPHA", "BET"));
            fixture.registry().edit(fixture.host(), other, "Beta", "alp");
            fixture.registry().edit(fixture.king(), coin, "alpha", "alp");
            assertEquals("alpha", stored(fixture.store(), coin.id()).name());
        }
    }

    @Test void invalidNamesUnitsAndRatesAreRejected() throws Exception {
        try (var fixture = open()) {
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "1", " ", "SKY"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "1", "a".repeat(129), "SKY"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "1", "ok", "a".repeat(17)));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "1", null, "SKY"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "0", "ok", "SKY"));
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.king(), coin, 0, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.king(), coin, 1, -1));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.member(), coin, 1, 1));
            Stored stored = stored(fixture.store(), coin.id());
            assertEquals(0, stored.proposedGold());
            assertEquals(0, stored.proposedUnits());
            assertNull(stored.proposer());
        }
    }

    @Test void proposeKeepsEffectiveRateAndApproveAppliesItOnce() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            fixture.registry().propose(fixture.king(), coin, 2, 3);
            Stored proposed = stored(fixture.store(), coin.id());
            assertEquals(0, proposed.gold());
            assertEquals(0, proposed.units());
            assertEquals(2, proposed.proposedGold());
            assertEquals(3, proposed.proposedUnits());
            assertEquals(fixture.king().toString(), proposed.proposer());

            UUID operator = UUID.randomUUID();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(fixture.king(), proposed.coin()));
            Exchange.Coin wrongProposal = new Exchange.Coin(proposed.id(), proposed.org(), proposed.name(),
                    proposed.unit(), proposed.gold(), proposed.units(), 9, 3, 0);
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(operator, wrongProposal));
            assertEquals(0, stored(fixture.store(), coin.id()).gold());

            fixture.registry().approve(operator, proposed.coin());
            Stored approved = stored(fixture.store(), coin.id());
            assertEquals(2, approved.gold());
            assertEquals(3, approved.units());
            assertEquals(0, approved.proposedGold());
            assertEquals(0, approved.proposedUnits());
            assertNull(approved.proposer());
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(operator, approved.coin()));

            fixture.registry().propose(fixture.king(), approved.coin(), 5, 7);
            Stored second = stored(fixture.store(), coin.id());
            assertEquals(2, second.gold());
            assertEquals(3, second.units());
            assertEquals(5, second.proposedGold());
            assertEquals(7, second.proposedUnits());
        }
    }

    @Test void approveRequiresProposerToRemainInOffice() throws Exception {
        try (var fixture = open()) {
            String org = fixture.independent().toString();
            fixture.registry().create(fixture.host(), org, "商会貨", "MER");
            Exchange.Coin coin = storedByOrg(fixture.store(), org).coin();
            fixture.registry().propose(fixture.host(), coin, 4, 1);
            Exchange.Coin proposed = stored(fixture.store(), coin.id()).coin();
            var orgs = new OrganizationRepository(fixture.store());
            orgs.change(fixture.independent(), fixture.host(), Change.PROMOTE, fixture.hostMember());
            orgs.change(fixture.independent(), fixture.host(), Change.RESIGN, fixture.host());
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(UUID.randomUUID(), proposed));
            assertEquals(0, stored(fixture.store(), coin.id()).gold());
            assertEquals(4, stored(fixture.store(), coin.id()).proposedGold());
        }
    }

    @Test void editInvalidatesProposalAndStaleSnapshotsAreRejected() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            fixture.registry().propose(fixture.king(), coin, 2, 3);
            Exchange.Coin proposed = stored(fixture.store(), coin.id()).coin();
            fixture.registry().edit(fixture.king(), proposed, "改名貨", "NEW");
            Stored edited = stored(fixture.store(), coin.id());
            assertEquals("改名貨", edited.name());
            assertEquals("NEW", edited.unit());
            assertEquals(0, edited.gold());
            assertEquals(0, edited.proposedGold());
            assertEquals(0, edited.proposedUnits());
            assertNull(edited.proposer());
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(UUID.randomUUID(), proposed));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(UUID.randomUUID(), edited.coin()));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.king(), proposed, 1, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().edit(fixture.member(), edited.coin(), "x", "y"));
            assertEquals("改名貨", stored(fixture.store(), coin.id()).name());
        }
    }

    @Test void deleteLogicallyRemovesCoinAndInvalidatesProposal() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            fixture.registry().propose(fixture.king(), coin, 2, 3);
            Exchange.Coin proposed = stored(fixture.store(), coin.id()).coin();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().delete(fixture.member(), proposed));
            assertEquals(0, stored(fixture.store(), coin.id()).deleted());
            fixture.registry().delete(fixture.king(), proposed);
            Stored deleted = stored(fixture.store(), coin.id());
            assertEquals(1, deleted.deleted());
            assertEquals(0, deleted.proposedGold());
            assertEquals(0, deleted.proposedUnits());
            assertNull(deleted.proposer());
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().edit(fixture.king(), deleted.coin(), "再起貨", "RE"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.king(), deleted.coin(), 1, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().delete(fixture.king(), deleted.coin()));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(UUID.randomUUID(), deleted.coin()));
        }
    }

    @Test void commonCoinCannotBeEditedDeletedProposedOrApproved() throws Exception {
        try (var fixture = open()) {
            Stored common = stored(fixture.store(), "G");
            Exchange.Coin coin = common.coin();
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().edit(fixture.king(), coin, "x", "y"));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().delete(fixture.king(), coin));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().propose(fixture.king(), coin, 1, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().approve(UUID.randomUUID(), coin));
            assertThrows(IllegalArgumentException.class,
                    () -> fixture.registry().create(fixture.king(), "G", "x", "y"));
            Stored after = stored(fixture.store(), "G");
            assertEquals(common.name(), after.name());
            assertEquals(common.unit(), after.unit());
            assertEquals(1, after.gold());
            assertEquals(1, after.units());
            assertEquals(0, after.deleted());
        }
    }

    @Test void retireLogicallyDeletesOnlyTheNamedOrganizationsCoins() throws Exception {
        try (var fixture = open()) {
            fixture.registry().create(fixture.king(), "1", "青空貨", "SKY");
            fixture.registry().create(fixture.host(), fixture.independent().toString(), "商会貨", "MER");
            Exchange.Coin coin = storedByOrg(fixture.store(), "1").coin();
            fixture.registry().propose(fixture.king(), coin, 2, 3);
            fixture.store().transaction(connection -> {
                CoinRegistry.retire(connection, "01");
                return null;
            });
            Stored retired = stored(fixture.store(), coin.id());
            assertEquals(1, retired.deleted());
            assertEquals(0, retired.proposedGold());
            assertEquals(0, retired.proposedUnits());
            assertNull(retired.proposer());
            assertEquals(0, stored(fixture.store(), "G").deleted());
            assertEquals(0, storedByOrg(fixture.store(), fixture.independent().toString()).deleted());
            fixture.store().transaction(connection -> {
                CoinRegistry.retire(connection, "2");
                return null;
            });
            assertThrows(IllegalArgumentException.class, () -> fixture.store().transaction(connection -> {
                CoinRegistry.retire(connection, "不正");
                return null;
            }));
        }
    }
}
