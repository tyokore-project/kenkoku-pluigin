package jp.tyokore.kenkoku.infrastructure.storage;

import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints.Result;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.ExchangeRepository;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.territory.TerritoryRepository;
import jp.tyokore.kenkoku.infrastructure.territory.GuestRepository;
import jp.tyokore.kenkoku.infrastructure.territory.Territories.Plot;
import static jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action.*;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the storage operations against a real external database when one is
 * configured. Set KENKOKU_TEST_DB_URL (database name must end with _test),
 * KENKOKU_TEST_DB_DRIVER (MYSQL or POSTGRESQL), KENKOKU_TEST_DB_USER and
 * KENKOKU_TEST_DB_PASSWORD.
 */
class ExternalDatabaseTest {
    @Test void countsWorkOnSqlite(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        try (var store = JdbcStore.open(folder)) {
            checkCounts(store);
        }
    }

    private static Coin currency(Exchange fx, UUID player, String name) throws Exception {
        return fx.list(player).stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow();
    }

    private static void checkExchange(JdbcStore store) throws Exception {
        UUID host = UUID.randomUUID(), operator = UUID.randomUUID(), buyer = UUID.randomUUID();
        var countries = new CountryRepository(store);
        var orgs = new OrganizationRepository(store);
        var balances = new BalanceRepository(store);
        var treasury = new TreasuryRepository(store);
        int number = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        String country = Integer.toString(number);
        countries.create(number, "FX " + country);
        countries.addKing(number, host, false);
        var group = orgs.create(host, "Club " + country);
        var fx = new ExchangeRepository(store, "共通通貨", "G");
        String a = "A" + country, b = "B" + country;
        fx.create(host, country, a, a);
        fx.create(host, group.toString(), b, b);
        fx.propose(host, currency(fx, host, a), 1, 10);
        fx.propose(host, currency(fx, host, b), 1, 4);
        assertTrue(fx.approvable(host).stream().noneMatch(c -> c.name().equals(a)));
        assertTrue(fx.approvable(operator).stream().anyMatch(c -> c.name().equals(a)));
        fx.approve(operator, currency(fx, operator, a));
        fx.approve(operator, currency(fx, operator, b));
        balances.set(host, 100);
        treasury.transfer(host, country, 100, DEPOSIT);
        assertThrows(IllegalArgumentException.class, () -> fx.transfer(buyer, country, 1, true));
        fx.transfer(host, country, 9, true);
        assertEquals(91, treasury.balance(host, country));
        balances.set(buyer, 20);
        var buy = fx.quote(currency(fx, buyer, "共通通貨"), currency(fx, buyer, a), 10);
        fx.exchange(buyer, buy);
        assertThrows(IllegalArgumentException.class, () -> fx.exchange(buyer, buy));
        assertEquals(10, balances.get(buyer));
        var swap = fx.quote(currency(fx, buyer, a), currency(fx, buyer, b), 100);
        assertThrows(IllegalArgumentException.class, () -> fx.exchange(buyer, swap));
        assertEquals(100, currency(fx, buyer, a).balance());
        assertEquals(0, fx.reserve(host, country).locked());
        fx.transfer(host, country, 1, true);
        fx.exchange(buyer, swap);
        assertEquals(0, currency(fx, buyer, a).balance());
        assertEquals(40, currency(fx, buyer, b).balance());
        assertEquals(10, balances.get(buyer));
        assertEquals(new Exchange.Reserve(10, 10), fx.reserve(host, country));
        assertThrows(IllegalArgumentException.class, () -> fx.transfer(host, country, 1, false));
        fx.exchange(buyer, fx.quote(currency(fx, buyer, "共通通貨"), currency(fx, buyer, a), 10));
        assertEquals(new Exchange.Reserve(10, 0), fx.reserve(host, country));
        var accounts = balances.wallets();
        var issued = currency(fx, buyer, a);
        assertEquals("G", accounts.selected(buyer).coin().id());
        assertTrue(accounts.choices(buyer).stream().noneMatch(c -> c.id().equals(issued.id())));
        assertThrows(IllegalArgumentException.class, () -> accounts.select(buyer, issued.id(), 10));
        assertFalse(accounts.adjust(buyer, issued.id(), -10));
        assertThrows(IllegalArgumentException.class, () -> accounts.select(host, issued.id(), 3));
        accounts.select(host, issued.id(), 10);
        assertEquals(10, accounts.selected(host).amount());
        assertEquals(0, accounts.selected(host).coin().balance());
        assertTrue(accounts.adjust(host, issued.id(), 10));
        assertFalse(accounts.adjust(host, issued.id(), Long.MAX_VALUE));
        assertTrue(accounts.adjust(host, issued.id(), -10));
        assertFalse(accounts.adjust(host, issued.id(), -1));
        assertEquals(100, accounts.coin(buyer, issued.id()).balance());
        var recovery = new jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery(store);
        var pending = new jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Pending(host,
                jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Kind.DEPOSIT, 10, issued.id(), a);
        assertTrue(recovery.begin(pending));
        assertEquals(pending, recovery.pending(host).orElseThrow());
        recovery.complete(host);
        treasury.transfer(host, country, 90, WITHDRAW);
        assertThrows(IllegalArgumentException.class, () -> countries.delete(number));
        fx.transfer(host, country, 10, false);
        treasury.transfer(host, country, 10, WITHDRAW);
        countries.deleteReleasingMembers(number, 1);
        assertThrows(IllegalArgumentException.class, () -> accounts.selected(host));
        assertFalse(accounts.adjust(host, issued.id(), 10));
        accounts.select(host, "G", 1);
        orgs.disband(group, host, true);
        assertTrue(fx.list(buyer).stream().noneMatch(c -> c.name().equals(a) || c.name().equals(b)));
        long retained = store.execute(c -> {
            try (var sql = c.prepareStatement("SELECT SUM(amount) FROM currency_balances WHERE player_uuid=?")) {
                sql.setString(1, buyer.toString());
                try (var rows = sql.executeQuery()) { rows.next(); return rows.getLong(1); }
            }
        });
        assertEquals(140, retained);
    }

    private static void checkCounts(JdbcStore store) throws Exception {
        int id = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        var counts = new TradeExecutionCounts(store);
        counts.increment(id);
        new TradeExecutionCounts(store).increment(id);
        counts.increment(id + 1);
        store.execute(connection -> {
            try (var query = connection.prepareStatement(
                    "SELECT count FROM trade_execution_counts WHERE trade_id IN (?, ?) ORDER BY trade_id")) {
                query.setInt(1, id);
                query.setInt(2, id + 1);
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(2, rows.getLong(1));
                    assertTrue(rows.next());
                    assertEquals(1, rows.getLong(1));
                }
            }
            return null;
        });
    }

    @Test void countryOrganizationsOnSqlite(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        try (var store = JdbcStore.open(folder)) {
            checkOrganizations(store);
            checkIndependentOrganizations(store);
            checkCastes(store);
            checkTreasury(store);
            checkTerritories(store);
            checkExchange(store);
        }
    }

    @Test void legacyTreasurySurvivesUpgradeAndFailedPointUpdate(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        try (var source = JdbcStore.open(folder.resolve("legacy"));
             var target = JdbcStore.open(folder.resolve("upgraded"))) {
            var king = UUID.randomUUID();
            var countries = new CountryRepository(source);
            new NationalityRepository(source);
            countries.create(1, "Legacy");
            countries.addKing(1, king, false);
            var funds = new BalanceRepository(source);
            funds.set(king, 25);
            var fx = new ExchangeRepository(source, "共通通貨", "G");
            fx.create(king, "1", "移行貨", "G");
            fx.propose(king, currency(fx, king, "移行貨"), 1, 2);
            fx.approve(UUID.randomUUID(), currency(fx, king, "移行貨"));
            var quote = fx.quote(currency(fx, king, "共通通貨"), currency(fx, king, "移行貨"), 5);
            source.execute(c -> {
                try (var sql = c.createStatement()) {
                    sql.executeUpdate("CREATE TRIGGER fx_fail BEFORE INSERT ON exchange_history BEGIN SELECT RAISE(ABORT, 'abort'); END");
                }
                return null;
            });
            assertThrows(java.sql.SQLException.class, () -> fx.exchange(king, quote));
            assertEquals(25, funds.get(king));
            assertEquals(0, currency(fx, king, "移行貨").balance());
            source.execute(c -> {
                try (var sql = c.createStatement()) { sql.executeUpdate("DROP TRIGGER fx_fail"); }
                return null;
            });
            fx.exchange(king, quote);
            funds.wallets().select(king, quote.to().id(), 100);
            new TreasuryRepository(source).transfer(king, "1", 20, DEPOSIT);
            source.execute(c -> {
                try (var sql = c.createStatement()) {
                    sql.executeUpdate("DROP TABLE territory_guests");
                    sql.executeUpdate("DROP TABLE territories");
                }
                return null;
            });
            new CountryRepository(target);
            new NationalityRepository(target);
            new BalanceRepository(target);
            assertTrue(DatabaseMigrator.copy(source, target).skippedTables().isEmpty());
            var copied = new BalanceRepository(target).wallets().selected(king);
            assertEquals(quote.to().id(), copied.coin().id());
            assertEquals(10, copied.coin().balance());
            assertEquals(100, copied.amount());
            var land = new TerritoryRepository(target);
            var plot = new Plot("world", "minecraft:overworld", 0, 0);
            // No point table yet. Failure after the debit must undo the entire claim.
            assertThrows(java.sql.SQLException.class, () -> land.claim(king, 1, plot, 20));
            assertTrue(land.owner(plot).isEmpty());
            var treasury = new TreasuryRepository(target);
            assertEquals(20, treasury.balance(king, "1"));
            assertEquals(1, treasury.history(king, "1").size());
            new TeleportPointRepository(target);
            assertEquals(0, land.claim(king, 1, plot, 20));
            new CountryRepository(target).delete(1);
            assertTrue(land.owner(plot).isEmpty());
        }
    }

    private static void checkTerritories(JdbcStore store) throws Exception {
        UUID king = UUID.randomUUID(), member = UUID.randomUUID(), guest = UUID.randomUUID();
        int country = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        String id = Integer.toString(country);
        var countries = new CountryRepository(store);
        var nationals = new NationalityRepository(store);
        var balances = new BalanceRepository(store);
        var treasury = new TreasuryRepository(store);
        var land = new TerritoryRepository(store);
        var guests = new GuestRepository(store);
        var points = new TeleportPointRepository(store);
        var plot = new Plot("land" + id, "minecraft:overworld", -1, 0);
        var point = new TeleportPoint("pt" + id, plot.world(), plot.dimension(), -0.1, 64, 0, 0, 0, null, 10);
        points.save(country, point);
        var boundary = new TeleportPoint("edge" + id, plot.world(), plot.dimension(), 15.9999999, 250, 0, 0, 0, null);
        points.create(boundary);
        assertEquals(boundary, points.find(boundary.name()).orElseThrow().point());
        countries.create(country, "Land " + id);
        countries.addKing(country, king, false);
        nationals.assign(member, country);
        balances.set(member, 100);
        treasury.transfer(member, id, 100, DEPOSIT);
        assertEquals(country, land.kingdom(king).id());
        assertThrows(IllegalArgumentException.class, () -> land.kingdom(member));
        assertThrows(IllegalArgumentException.class, () -> land.claim(member, country, plot, 1));
        assertThrows(IllegalArgumentException.class, () -> land.claim(king, country, plot, 101));
        assertTrue(land.owner(plot).isEmpty());
        var personal = new PlayerPointRepository(store, points, 1000, 1);
        var home = new TeleportPoint("home" + id, plot.world(), plot.dimension(), -1, 114, 0, 0, 0, null);
        assertEquals(Result.INSUFFICIENT, personal.register(member, home));
        balances.set(member, 1000);
        assertEquals(Result.OK, personal.register(member, home));
        assertEquals(0, balances.get(member));
        assertEquals(Result.DUPLICATE, personal.register(member, home));
        assertEquals(50, land.claim(king, country, plot, 50));
        var mine = personal.owned(member).getFirst();
        assertEquals(country, mine.point().countryId());
        assertEquals(Result.DENIED, personal.delete(guest, mine));
        assertEquals(Result.TOO_CLOSE, personal.move(member, mine, point));
        assertEquals(Result.OK, personal.move(member, mine, home));
        assertEquals(Result.OK, personal.fee(member, mine, 25));
        assertEquals(Result.DENIED, personal.delete(member, mine));
        var high = new TeleportPoint("high" + id, plot.world(), plot.dimension(), -1, 164, 0, 0, 0, null);
        assertEquals(Result.LIMIT, personal.register(member, high));
        assertEquals(country, points.find(country).orElseThrow().point().countryId());
        assertThrows(IllegalArgumentException.class, () -> land.claim(king, country, plot, 50));
        assertEquals(50, treasury.balance(member, id));
        assertEquals(2, treasury.history(member, id).size());
        assertTrue(treasury.history(member, id).stream().anyMatch(e -> e.action() == CLAIM && e.amount() == 50));
        assertEquals(0, balances.get(king));
        assertTrue(land.canBuild(member, plot));
        assertFalse(land.canBuild(guest, plot));
        assertTrue(land.canBuild(guest, new Plot(plot.world(), "minecraft:the_end", -1, 0)));
        assertThrows(IllegalArgumentException.class, () -> guests.invite(country, member, king));
        var old = guests.invite(country, guest, member);
        nationals.leave(member);
        nationals.assign(member, country);
        var invite = guests.invite(country, guest, member);
        assertThrows(IllegalArgumentException.class, () -> guests.accept(old));
        assertFalse(guests.isPending(old));
        assertTrue(guests.isPending(invite));
        var expected = new GuestRepository.Revocable(country, guests.countryName(country), guest);
        assertTrue(guests.revocable(member).contains(expected));
        assertTrue(guests.revocable(king).contains(expected));
        assertTrue(guests.revocable(guest).isEmpty());
        guests.cancel(old);
        assertFalse(land.canBuild(guest, plot));
        guests.accept(invite);
        assertFalse(guests.isPending(invite));
        assertThrows(IllegalArgumentException.class, () -> guests.accept(invite));
        assertThrows(IllegalArgumentException.class, () -> guests.revoke(country, guest, guest));
        assertTrue(land.canBuild(guest, plot));
        guests.revoke(country, guest, king);
        assertFalse(land.canBuild(guest, plot));
        var revoked = guests.invite(country, guest, member);
        guests.revoke(country, guest, member);
        assertFalse(guests.isPending(revoked));
        assertThrows(IllegalArgumentException.class, () -> guests.accept(revoked));
        guests.accept(guests.invite(country, guest, member));
        assertEquals(Result.DENIED, personal.register(guest, high));
        store.execute(c -> c.createStatement().executeUpdate(
                "UPDATE territory_guests SET expires_at = 1 WHERE country_id = " + country));
        assertFalse(land.canBuild(guest, plot));
        assertThrows(IllegalArgumentException.class, () -> land.release(member, country, plot));
        balances.set(guest, 500);
        assertThrows(IllegalArgumentException.class, () -> balances.settleFare(guest, home, 501, 25));
        assertTrue(treasury.history(member, id).stream().noneMatch(e -> e.action() == FARE));
        assertEquals(50, treasury.balance(member, id));
        assertTrue(balances.settleFare(guest, home, 125, 25));
        assertEquals(375, balances.get(guest));
        assertEquals(75, treasury.balance(member, id));
        assertTrue(treasury.history(member, id).stream().anyMatch(e ->
                e.action() == FARE && e.actor().equals(guest) && e.amount() == 25));
        land.release(king, country, plot);
        assertTrue(balances.settleFare(guest, home, 125, 25));
        assertEquals(250, balances.get(guest));
        assertEquals(75, treasury.balance(member, id));
        assertNull(personal.owned(member).getFirst().point().countryId());
        assertEquals(point, points.find(country).orElseThrow().point());
        assertEquals(75, treasury.balance(member, id));
        assertEquals(0, land.claim(king, country, plot, 75));
        countries.deleteReleasingMembers(country, 1);
        var released = personal.owned(member).getFirst();
        assertNull(released.point().countryId());
        assertEquals(Result.OK, personal.rename(member, released, "new" + id));
        assertEquals(Result.OK, personal.delete(member, personal.owned(member).getFirst()));
        assertTrue(land.owner(plot).isEmpty());
        assertEquals(point, points.find(country).orElseThrow().point());
    }

    private static void checkTreasury(JdbcStore store) throws Exception {
        UUID host = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        int country = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        String id = Integer.toString(country);
        var balances = new BalanceRepository(store);
        balances.set(member, 100);
        var countries = new CountryRepository(store);
        var nationals = new NationalityRepository(store);
        countries.create(country, "Town " + host);
        countries.addKing(country, host, false);
        nationals.assign(member, country);
        var orgs = new OrganizationRepository(store);
        UUID org = orgs.create(host, "Fund");
        var treasury = new TreasuryRepository(store);
        assertEquals(0, treasury.balance(member, id));
        assertEquals(70, treasury.transfer(member, id, 70, DEPOSIT));
        assertEquals(30, balances.get(member));
        assertThrows(IllegalArgumentException.class, () -> countries.delete(country));
        assertThrows(IllegalArgumentException.class, () -> countries.deleteReleasingMembers(country, 1));
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(member, id, 1, WITHDRAW));
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(member, id, 31, DEPOSIT));
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(host, id, 71, WITHDRAW));
        UUID investigator = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> treasury.history(investigator, id));
        assertEquals(treasury.history(member, id), treasury.investigate(investigator, "0" + id));
        assertTrue(treasury.investigate(investigator, org.toString()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> treasury.balance(investigator, id));
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(investigator, id, 1, WITHDRAW));
        store.execute(connection -> {
            try (var query = connection.prepareStatement(
                    "SELECT org_id, viewed_at, entry_count FROM treasury_history_access WHERE viewer_uuid = ? ORDER BY entry_count")) {
                query.setString(1, investigator.toString());
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(org.toString(), rows.getString(1));
                    assertEquals(0, rows.getInt(3));
                    assertTrue(rows.next());
                    assertEquals(id, rows.getString(1));
                    assertTrue(rows.getLong(2) > 0);
                    assertEquals(1, rows.getInt(3));
                    assertFalse(rows.next());
                }
            }
            return null;
        });
        var entry = treasury.history(member, id).getFirst();
        assertEquals(member, entry.actor());
        assertEquals(70, entry.amount());
        assertEquals(DEPOSIT, entry.action());
        assertEquals("G", entry.currency());
        assertEquals(id, entry.org());
        assertTrue(entry.timestamp() > 0);
        nationals.leave(member);
        assertThrows(IllegalArgumentException.class, () -> treasury.transfer(member, id, 1, DEPOSIT));
        assertThrows(IllegalArgumentException.class, () -> treasury.history(member, id));
        assertEquals(0, treasury.transfer(host, id, 70, WITHDRAW));
        assertEquals(70, balances.get(host));
        assertEquals(2, treasury.history(host, id).size());
        assertEquals(70, treasury.transfer(host, org.toString(), 70, DEPOSIT));
        assertThrows(IllegalArgumentException.class, () -> orgs.disband(org, host, true));
        assertEquals(0, treasury.transfer(host, org.toString(), 70, WITHDRAW));
        orgs.change(org, host, Change.ADD, member);
        assertEquals(2, treasury.history(member, org.toString()).size());
        orgs.change(org, member, Change.LEAVE, member);
        assertThrows(IllegalArgumentException.class, () -> treasury.history(member, org.toString()));
        long now = System.currentTimeMillis();
        long cutoff = now - java.time.Duration.ofDays(180).toMillis();
        store.execute(connection -> {
            try (var sql = connection.prepareStatement("""
                    UPDATE treasury_history_access SET viewed_at = CASE WHEN entry_count = 0 THEN ? ELSE ? END
                    WHERE viewer_uuid = ?
                    """)) {
                sql.setLong(1, cutoff - 1);
                sql.setLong(2, cutoff);
                sql.setString(3, investigator.toString());
                assertEquals(2, sql.executeUpdate());
            }
            try (var sql = connection.prepareStatement(
                    "UPDATE treasury_history SET occurred_at = 1 WHERE org_id = ? AND direction = 'DEPOSIT'")) {
                sql.setString(1, org.toString());
                assertEquals(1, sql.executeUpdate());
            }
            return null;
        });
        assertEquals(1, treasury.history(host, org.toString()).size());
        assertEquals(2, treasury.purgeExpiredHistory(now));
        assertEquals(0, treasury.purgeExpiredHistory(now));
        assertEquals(1, treasury.purgeExpiredHistory(now + 1));
        assertEquals(2, treasury.history(host, id).size());
        orgs.disband(org, host, true);
        countries.deleteReleasingMembers(country, 2);
        assertThrows(IllegalArgumentException.class, () -> treasury.balance(host, id));
    }

    private static void checkCastes(JdbcStore store) throws Exception {
        var countries = new CountryRepository(store);
        var nationals = new NationalityRepository(store);
        var organizations = new OrganizationRepository(store);
        UUID host = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        int country = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        countries.create(country, "Caste " + host);
        countries.addKing(country, host, false);
        nationals.assign(member, country);
        UUID org = organizations.create(host, "Caste");
        organizations.change(org, host, Change.ADD, member);

        var castes = new CasteRepository(store);
        String national = Integer.toString(country);
        String independent = org.toString();
        assertEquals(List.of(national, independent), castes.scopes(member));
        for (String id : List.of(national, independent)) {
            assertTrue(castes.show(id, host, member).isEmpty());
            var entry = new CasteRepository.Caste(1, "First");
            assertThrows(IllegalArgumentException.class, () -> castes.define(id, member, entry));
            assertThrows(IllegalArgumentException.class, () -> castes.list(id, outsider));
            assertThrows(IllegalArgumentException.class, () -> castes.show(id, outsider, member));
            castes.define(id, host, entry);
            assertEquals(List.of(entry), castes.list(id, member));
            assertThrows(IllegalArgumentException.class, () -> castes.assign(id, member, member, 1));
            assertThrows(IllegalArgumentException.class, () -> castes.assign(id, host, outsider, 1));
            castes.assign(id, host, member, 1);
            assertThrows(IllegalArgumentException.class, () -> castes.assign(id, host, member, 2));
            assertEquals(entry, castes.show(id, member, member).orElseThrow());
        }
        castes.define(independent, host, new CasteRepository.Caste(1, "New Name"));
        assertEquals("First", castes.show(national, member, member).orElseThrow().name());
        organizations.change(org, host, Change.PROMOTE, member);
        organizations.change(org, member, Change.RESIGN, member);
        assertEquals("New Name", new CasteRepository(store).show(independent, host, member).orElseThrow().name());
        castes.define(national, host, new CasteRepository.Caste(2, "Second"));
        castes.assign(national, host, member, 2);
        assertEquals(2, castes.show(national, host, member).orElseThrow().level());
        castes.assign(national, host, member, null);
        assertTrue(castes.show(national, host, member).isEmpty());
        castes.assign(national, host, member, 1);
        nationals.leave(member);
        nationals.assign(member, country);
        organizations.change(org, host, Change.REMOVE, member);
        organizations.change(org, host, Change.ADD, member);
        assertTrue(castes.show(national, host, member).isEmpty());
        assertTrue(castes.show(independent, host, member).isEmpty());
        organizations.change(org, member, Change.LEAVE, member);
        organizations.disband(org, host, true);
        countries.deleteReleasingMembers(country, 123L);
        assertTrue(castes.scopes(host).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> castes.list(national, host));
        assertThrows(IllegalArgumentException.class, () -> castes.list(independent, host));
    }

    private static void checkIndependentOrganizations(JdbcStore store) throws Exception {
        var orgs = new OrganizationRepository(store);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> orgs.create(a, " "));
        UUID first = orgs.create(a, "Test Club");
        UUID second = orgs.create(b, "Test Club");
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.ADD, c));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, a, Change.RESIGN, a));
        assertThrows(IllegalArgumentException.class, () -> orgs.disband(first, b, false));
        assertEquals("Test Club", orgs.disband(first, a, false));
        orgs.change(first, a, Change.ADD, b);
        assertThrows(IllegalArgumentException.class, () -> orgs.disband(first, a, true));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.RESIGN, b));
        assertEquals(2, orgs.memberships(b).size());
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, a, Change.ADD, b));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.PROMOTE, b));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, a, Change.LEAVE, b));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, a, Change.LEAVE, a));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, a, Change.REMOVE, a));
        orgs.change(first, a, Change.PROMOTE, b);
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.REMOVE, a));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.RESIGN, a));
        assertThrows(IllegalArgumentException.class, () -> orgs.disband(first, a, true));
        orgs.change(first, a, Change.RESIGN, a);
        assertEquals(List.of(new OrganizationRepository.Membership(first, "Test Club", false)), orgs.memberships(a));
        orgs.change(first, a, Change.LEAVE, a);
        assertTrue(orgs.memberships(a).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.LEAVE, b));
        orgs.change(first, b, Change.ADD, c);
        assertFalse(orgs.memberships(c).getFirst().host());
        orgs.change(first, b, Change.REMOVE, c);
        assertTrue(orgs.memberships(c).isEmpty());
        orgs.change(second, b, Change.ADD, c);
        orgs.change(second, c, Change.LEAVE, c);
        assertTrue(orgs.memberships(c).isEmpty());
        assertEquals(java.util.Set.of(
                new OrganizationRepository.Membership(first, "Test Club", true),
                new OrganizationRepository.Membership(second, "Test Club", true)),
                java.util.Set.copyOf(new OrganizationRepository(store).memberships(b)));
        assertEquals("Test Club", orgs.disband(first, b, false));
        orgs.disband(first, b, true);
        assertEquals(List.of(new OrganizationRepository.Membership(second, "Test Club", true)), orgs.memberships(b));
        assertThrows(IllegalArgumentException.class, () -> orgs.disband(first, b, true));
        assertThrows(IllegalArgumentException.class, () -> orgs.change(first, b, Change.ADD, a));
        store.execute(connection -> {
            try (var query = connection.prepareStatement("""
                    SELECT name FROM independent_organizations o
                    JOIN independent_retirements r ON o.org_id = r.org_id WHERE o.org_id = ?
                    """)) {
                query.setString(1, first.toString());
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals("Test Club", rows.getString(1));
                }
            }
            return null;
        });
    }

    private static void checkOrganizations(JdbcStore store) throws Exception {
        var countries = new CountryRepository(store);
        var members = new NationalityRepository(store);
        new RoleRepository(store);
        var king = UUID.randomUUID();
        var other = UUID.randomUUID();
        int id = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        countries.create(id, "Town " + king);
        countries.addKing(id, king, true);
        countries.addKing(id, other, true);
        assertThrows(IllegalArgumentException.class, () -> members.leave(king));
        assertThrows(IllegalArgumentException.class, () -> members.leaveRecordingHistory(king, 1));
        assertTrue(new jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository(store)
                .entries(king).isEmpty());
        assertEquals("host", role(store, king));
        countries.removeKing(id, king);
        assertEquals("member", role(store, king));
        assertEquals("host", role(store, other));
        members.leaveRecordingHistory(king, 2);
        assertNull(role(store, king));
        countries.save(new CountryRepository.Country(id, "Town " + king, List.of(king, other)));
        new NationalityRepository(store);
        assertNull(role(store, king));
        countries.deleteReleasingMembers(id, 3);
        assertNull(role(store, other));
        store.execute(connection -> {
            try (var query = connection.prepareStatement(
                    "SELECT deleted FROM country_organizations WHERE country_id = ?")) {
                query.setInt(1, id);
                try (var rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals(1, rows.getInt(1));
                }
            }
            return null;
        });
    }

    private static String role(JdbcStore store, UUID player) throws Exception {
        return store.execute(connection -> {
            try (var query = connection.prepareStatement(
                    "SELECT member_role FROM country_organization_members WHERE player_uuid = ?")) {
                query.setString(1, player.toString());
                try (var rows = query.executeQuery()) {
                    return rows.next() ? rows.getString(1) : null;
                }
            }
        });
    }

    @Test void balancesAndDefinitionsWorkOnTheConfiguredDatabase() throws Exception {
        String url = System.getenv("KENKOKU_TEST_DB_URL");
        boolean valid = url != null && url.split("\\?")[0].endsWith("_test");
        if (!valid && Boolean.parseBoolean(System.getenv("KENKOKU_TEST_DB_REQUIRED"))) {
            fail("External test database is required; set KENKOKU_TEST_DB_URL ending with _test");
        }
        assumeTrue(valid, "External test database is not configured");
        var driver = DatabaseSettings.Driver.valueOf(System.getenv().getOrDefault("KENKOKU_TEST_DB_DRIVER", "MYSQL"));
        var settings = new DatabaseSettings(driver, url, System.getenv("KENKOKU_TEST_DB_USER"),
                System.getenv("KENKOKU_TEST_DB_PASSWORD"));
        try (var store = JdbcStore.open(settings)) {
            checkOrganizations(store);
            checkIndependentOrganizations(store);
            checkCastes(store);
            checkTreasury(store);
            checkTerritories(store);
            checkExchange(store);
            checkCounts(store);
            var balances = new BalanceRepository(store);
            var definitions = new NpcDefinitionRepository(store);
            var player = UUID.randomUUID();
            var countries = new CountryRepository(store);
            var members = new NationalityRepository(store);
            var roles = new RoleRepository(store);
            int countryId = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
            assertTrue(countries.findAny(countryId).isEmpty());
            countries.save(new CountryRepository.Country(countryId, "New Town " + player, List.of()));
            countries.addKing(countryId, player, true);
            assertEquals(List.of("king"), roles.rolesOf(player));
            countries.removeKing(countryId, player);
            assertTrue(roles.rolesOf(player).isEmpty());
            assertEquals(countryId, members.countryOf(player).orElseThrow());

            assertTrue(balances.deposit(player, 100));
            assertTrue(balances.withdraw(player, 40));
            assertFalse(balances.withdraw(player, 61));
            assertEquals(60, balances.get(player));
            assertEquals(BalanceRepository.QuestSettlement.SETTLED, balances.settleQuest(player, 7, 2, 10, 5));
            assertEquals(1, balances.questCount(player, 7));

            var trade = new TradeFileDefinition("External", Type.QUEST,
                    new TradeTerms(3, List.of(new ItemAmount("minecraft:stone", 2))), 1,
                    List.of(new ItemAmount("minecraft:paper", 1)), null);
            var npc = new NpcFileDefinition(9001, "External-" + player, NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(9101, 0, "minecraft:emerald", trade)));
            definitions.replace(npc);
            assertEquals(npc, definitions.npc(9001).orElseThrow());
            assertEquals(trade, definitions.trade(9101).orElseThrow());
        }
    }
}
