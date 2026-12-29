package jp.tyokore.kenkoku.infrastructure.treasury;

import java.util.List;
import java.util.UUID;

public interface Treasury {
    enum Action { BALANCE, DEPOSIT, WITHDRAW, HISTORY, CLAIM, FARE, RES_DEP, RES_WD }
    record Entry(String org, String currency, UUID actor, long timestamp, long amount, Action action) {}

    long balance(UUID actor, String org) throws java.sql.SQLException;
    long transfer(UUID actor, String org, long amount, Action action) throws java.sql.SQLException;
    List<Entry> investigate(UUID actor, String org) throws java.sql.SQLException;
    List<Entry> history(UUID actor, String org) throws java.sql.SQLException;
}
