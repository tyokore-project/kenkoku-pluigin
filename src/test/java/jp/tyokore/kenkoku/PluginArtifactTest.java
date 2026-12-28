package jp.tyokore.kenkoku;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Runs after packaging: checks the shaded JAR and the runtime dependencies. */
class PluginArtifactTest {
    @Test void runtimeDependenciesAndCommandDefinitionsAreAvailable() throws Exception {
        for (String type : List.of("org.sqlite.JDBC", "com.typesafe.config.Config",
                "org.apache.commons.csv.CSVFormat", "com.mysql.cj.jdbc.Driver", "org.postgresql.Driver")) {
            assertNotNull(Class.forName(type), type);
        }
        assertNotNull(getClass().getResource("/config.yml"));
        var yaml = new YamlConfiguration();
        try (var source = new InputStreamReader(getClass().getResourceAsStream("/plugin.yml"), StandardCharsets.UTF_8)) {
            yaml.load(source);
        }
        var commands = yaml.getConfigurationSection("commands");
        assertTrue(commands.getKeys(false).containsAll(List.of(
                "ptp", "pts", "ptlist", "kbalance", "npcspawn", "npcupdate", "kitem", "kembed",
                "kcountry", "korg", "treasury", "knationality", "krole")));
        for (String removed : List.of("kgive", "ksystemitem", "countryupdate")) {
            assertFalse(commands.contains(removed), removed);
        }
        assertEquals(Boolean.FALSE, yaml.get("permissions.kenkoku.treasury.investigate.default"));
        assertEquals("kenkoku.item.admin", yaml.getString("commands.kitem.permission"));
        assertEquals("kenkoku.country.admin", yaml.getString("commands.kcountry.permission"));
    }

    @Test void shadedJarContainsRuntimeDependenciesButNotProvidedOrTestOnes() throws Exception {
        Path jar;
        try (var files = Files.list(Path.of("target"))) {
            jar = files.filter(path -> path.getFileName().toString().matches("kenkoku-plugin-\\d.*\\.jar"))
                    .findFirst().orElseThrow(() -> new AssertionError("The shaded JAR was not built"));
        }
        try (var zip = new ZipFile(jar.toFile())) {
            for (String entry : List.of("plugin.yml", "config.yml", "jp/tyokore/kenkoku/KenkokuPlugin.class",
                    "org/sqlite/JDBC.class", "com/typesafe/config/Config.class",
                    "org/apache/commons/csv/CSVFormat.class", "com/mysql/cj/jdbc/Driver.class",
                    "org/postgresql/Driver.class")) {
                assertNotNull(zip.getEntry(entry), entry);
            }
            for (String entry : List.of("org/bukkit/Bukkit.class", "org/junit/jupiter/api/Test.class",
                    "org/mockito/Mockito.class", "ch/njol/skript/Skript.class")) {
                assertNull(zip.getEntry(entry), entry);
            }
        }
    }
}
