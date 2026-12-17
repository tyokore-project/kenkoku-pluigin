package jp.tyokore.kenkoku.infrastructure.country;

import com.typesafe.config.ConfigRenderOptions;
import com.typesafe.config.ConfigValueFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import org.yaml.snakeyaml.Yaml;

/**
 * Writes one country as a definition file that the country reload reads back.
 * The file holds the master name and the kings; nationalities and deletion
 * state stay in the database.
 */
public final class CountryDefinitionWriter {
    /** The file extension read back for each supported format. */
    public static String extension(String format) {
        return switch (format) {
            case "hocon" -> ".conf";
            case "json" -> ".json";
            case "yaml" -> ".yml";
            case "csv" -> throw new IllegalArgumentException("CSV is not supported for country files");
            default -> throw new IllegalArgumentException("Unknown country format " + format);
        };
    }

    public void write(Path file, Country country, String format) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, render(country, format));
    }

    public String render(Country country, String format) {
        Map<String, Object> root = root(country);
        return switch (format) {
            case "hocon" -> ConfigValueFactory.fromMap(root)
                    .render(ConfigRenderOptions.defaults().setOriginComments(false));
            case "json" -> ConfigValueFactory.fromMap(root)
                    .render(ConfigRenderOptions.concise().setJson(true).setOriginComments(false));
            case "yaml" -> new Yaml().dump(root);
            case "csv" -> throw new IllegalArgumentException("CSV is not supported for country files");
            default -> throw new IllegalArgumentException("Unknown country format " + format);
        };
    }

    private static Map<String, Object> root(Country country) {
        var root = new LinkedHashMap<String, Object>();
        root.put("id", country.id());
        root.put("name", country.name());
        root.put("kings", country.kings().stream().map(UUID::toString).toList());
        return root;
    }
}
