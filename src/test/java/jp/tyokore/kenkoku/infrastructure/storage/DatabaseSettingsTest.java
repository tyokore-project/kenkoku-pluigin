package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Path;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseSettingsTest {
    @Test void defaultsToSqliteInsideTheDataDirectory() throws Exception {
        var settings = DatabaseSettings.from(config(""), Path.of("data"));
        assertEquals(DatabaseSettings.Driver.SQLITE, settings.driver());
        assertTrue(settings.url().startsWith("jdbc:sqlite:"));
        assertTrue(settings.url().endsWith("kenkoku.db"));
    }

    @Test void buildsMysqlAndPostgresUrlsWithDriverDefaultPorts() throws Exception {
        var mysql = DatabaseSettings.from(config("""
                storage:
                  driver: mysql
                  database: kenkoku
                  user: kenkoku
                  password: ${DB_PASSWORD}
                """), Path.of("data"), name -> "secret");
        assertEquals(DatabaseSettings.Driver.MYSQL, mysql.driver());
        assertEquals("jdbc:mysql://127.0.0.1:3306/kenkoku", mysql.url());
        assertEquals("kenkoku", mysql.user());
        assertEquals("secret", mysql.password());

        var postgres = DatabaseSettings.from(config("""
                storage:
                  driver: postgresql
                  port: 5433
                  database: db
                  user: u
                  password: p
                """), Path.of("data"), name -> "p");
        assertEquals("jdbc:postgresql://127.0.0.1:5433/db", postgres.url());
    }

    @Test void expandsOnlyReferencedEnvironmentVariables() {
        assertEquals("a-secret-b", DatabaseSettings.expand("a-${SECRET}-b", Map.of("SECRET", "secret")::get));
        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.expand("${MISSING}", Map.<String, String>of()::get));
    }

    @Test void rejectsUnknownDrivers() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> DatabaseSettings.from(config("storage:\n  driver: oracle\n"), Path.of("data")));
    }

    private static YamlConfiguration config(String text) throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString(text);
        return config;
    }
}
