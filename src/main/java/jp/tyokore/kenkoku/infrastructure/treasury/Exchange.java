package jp.tyokore.kenkoku.infrastructure.treasury;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public interface Exchange {
    record Coin(String id, String org, String name, String unit, long gold, long units,
                long proposedGold, long proposedUnits, long balance) {}
    record Reserve(long deposited, long locked) {}
    record Quote(Coin from, Coin to, long amount, long gold, long received) {}

    List<Coin> list(UUID actor) throws SQLException;
    void create(UUID actor, String org, String name, String unit) throws SQLException;
    void edit(UUID actor, Coin coin, String name, String unit) throws SQLException;
    void delete(UUID actor, Coin coin) throws SQLException;
    void propose(UUID actor, Coin coin, long gold, long units) throws SQLException;
    List<Coin> approvable(UUID operator) throws SQLException;
    void approve(UUID operator, Coin coin) throws SQLException;
    Reserve reserve(UUID actor, String org) throws SQLException;
    Reserve transfer(UUID actor, String org, long amount, boolean deposit) throws SQLException;
    Quote quote(Coin from, Coin to, long amount);
    void exchange(UUID actor, Quote quote) throws SQLException;
}
