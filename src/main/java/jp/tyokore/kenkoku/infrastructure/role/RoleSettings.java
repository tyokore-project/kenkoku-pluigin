package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import java.util.Objects;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Role settings: definition directory (master data), the explicitly configured
 * legacy file ({@code roles.file}, null when {@code roles.directory} is used)
 * and whether permissions are applied.
 */
public record RoleSettings(Path directory, Path legacyFile, boolean applyPermissions) {
    public RoleSettings {
        Objects.requireNonNull(directory, "directory");
        if (directory.toString().isBlank()) throw new IllegalArgumentException("roles.directory must be non-blank");
    }

    public static RoleSettings from(ConfigurationSection config, Path dataFolder) {
        Objects.requireNonNull(config);
        Objects.requireNonNull(dataFolder);
        // Ignore the default from the bundled config.yml: an old file only sets roles.file.
        String directory = config.contains("roles.directory", true)
                ? config.getString("roles.directory") : null;
        Path legacyFile = null;
        if (directory == null) {
            // Backward compatibility: the old single-file setting names a file inside the role directory.
            String file = config.getString("roles.file");
            if (file == null || file.isBlank()) {
                directory = "roles";
            } else {
                Path parent = Path.of(file).getParent();
                directory = parent == null ? "." : parent.toString();
                // Explicitly read this file even when its extension is not .conf.
                legacyFile = dataFolder.resolve(file);
            }
        }
        if (directory.isBlank()) {
            throw new IllegalArgumentException("roles.directory must be non-blank");
        }
        return new RoleSettings(dataFolder.resolve(directory), legacyFile,
                config.getBoolean("roles.apply-permissions", true));
    }
}
