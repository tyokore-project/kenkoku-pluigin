package jp.tyokore.kenkoku.infrastructure.storage;

/** SQL differences between the supported databases. */
public enum SqlDialect {
    SQLITE, MYSQL, POSTGRESQL;

    /**
     * Suffix implementing "insert, or update the existing row".
     * Assignments may reference {@code excluded.column}.
     */
    public String upsert(String target, String assignments) {
        if (this != MYSQL) {
            return " ON CONFLICT" + (target.isEmpty() ? "" : " (" + target + ")") + " DO UPDATE SET " + assignments;
        }
        return " ON DUPLICATE KEY UPDATE " + assignments.replaceAll("excluded\\.(\\w+)", "VALUES($1)");
    }

    public String forUpdate() {
        return this == SQLITE ? "" : " FOR UPDATE";
    }

    /** Rewrites an INSERT so an existing row is left unchanged instead of failing. */
    public String insertIgnoringDuplicates(String insert) {
        return this == MYSQL ? insert.replaceFirst("(?i)INSERT", "INSERT IGNORE") : insert + " ON CONFLICT DO NOTHING";
    }
}
