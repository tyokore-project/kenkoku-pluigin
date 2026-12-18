package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;

/** Where and how to reach the database selected in config.yml. */
public record DatabaseSettings(Driver driver, String url, String user, String password) {
    public enum Driver { SQLITE, MYSQL, POSTGRESQL }

    public DatabaseSettings {
        Objects.requireNonNull(driver);
        if (url == null || url.isBlank()) throw new IllegalArgumentException("Database URL is required");
        if (driver != Driver.SQLITE && (user == null || user.isBlank())) {
            throw new IllegalArgumentException("Database user is required for " + driver);
        }
    }

    public static DatabaseSettings from(ConfigurationSection config, Path dataDirectory) {
        return from(config, dataDirectory, System::getenv);
    }

    static DatabaseSettings from(ConfigurationSection config, Path dataDirectory,
            Function<String, String> environment) {
        ConfigurationSection storage = config.getConfigurationSection("storage");
        String name = storage == null ? "sqlite" : storage.getString("driver", "sqlite");
        Driver driver = switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "sqlite" -> Driver.SQLITE;
            case "mysql" -> Driver.MYSQL;
            case "postgresql", "postgres" -> Driver.POSTGRESQL;
            default -> throw new IllegalArgumentException("Unknown storage driver " + name);
        };
        if (driver == Driver.SQLITE) {
            String file = storage == null ? "kenkoku.db" : storage.getString("file", "kenkoku.db");
            return new DatabaseSettings(driver, "jdbc:sqlite:" + dataDirectory.resolve(file), null, null);
        }
        Objects.requireNonNull(storage, "storage section is required");
        String host = storage.getString("host", "127.0.0.1");
        int port = storage.contains("port") ? storage.getInt("port") : (driver == Driver.MYSQL ? 3306 : 5432);
        String database = required(storage, "database");
        String user = required(storage, "user");
        String password = expand(required(storage, "password"), environment);
        String prefix = driver == Driver.MYSQL ? "jdbc:mysql://" : "jdbc:postgresql://";
        return new DatabaseSettings(driver, prefix + host + ":" + port + "/" + database, user, password);
    }

    private static String required(ConfigurationSection storage, String key) {
        String value = storage.getString(key);
        if (value == null) throw new IllegalArgumentException("storage." + key + " is required");
        return value;
    }

    /** Expands ${NAME} from the environment so secrets never have to be written into config.yml. */
    public static String expand(String value, Function<String, String> environment) {
        var matcher = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}").matcher(value);
        var result = new StringBuffer();
        while (matcher.find()) {
            String replacement = environment.apply(matcher.group(1));
            if (replacement == null) {
                throw new IllegalArgumentException(
                        "Environment variable " + matcher.group(1) + " referenced by storage config is not set");
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
