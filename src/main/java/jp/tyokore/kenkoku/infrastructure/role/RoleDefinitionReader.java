package jp.tyokore.kenkoku.infrastructure.role;

import com.typesafe.config.ConfigList;
import com.typesafe.config.ConfigObject;
import com.typesafe.config.ConfigValue;
import com.typesafe.config.ConfigValueType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionReader;

/**
 * Reads one HOCON file per role from the role directory (files starting with
 * '_' are examples and skipped). A missing directory yields
 * {@code fileOk=false}; each invalid role is reported in {@code errors} while
 * valid roles are still returned. LuckPerms integration is out of scope.
 */
public final class RoleDefinitionReader {
    public record LoadResult(Map<String, RoleDefinition> definitions, List<String> errors, boolean fileOk) {
        public LoadResult {
            definitions = Map.copyOf(definitions);
            errors = List.copyOf(errors);
        }
    }

    public LoadResult load(Path directory) {
        return load(directory, null);
    }

    /**
     * Also reads {@code legacyFile} (the old {@code roles.file}) when it exists
     * and the directory did not already yield the same file, whatever its
     * extension. Backups of the old file must stay outside the role directory:
     * every other {@code *.conf} there is read as a role file.
     */
    public LoadResult load(Path directory, Path legacyFile) {
        var errors = new ArrayList<String>();
        if (!Files.isDirectory(directory)) {
            errors.add("role directory not found: " + directory);
            return new LoadResult(Map.of(), errors, false);
        }
        List<Path> files = new ArrayList<>();
        try {
            // Only role files: the directory itself and the system roles under roles/system.
            files.addAll(list(directory));
            files.addAll(list(directory.resolve("system")));
            if (legacyFile != null && Files.isRegularFile(legacyFile)
                    && files.stream().noneMatch(file -> sameFile(file, legacyFile))) {
                files.add(legacyFile);
            }
        } catch (IOException e) {
            errors.add(directory.getFileName() + ": " + e.getMessage());
            return new LoadResult(Map.of(), errors, false);
        }
        var definitions = new LinkedHashMap<String, RoleDefinition>();
        for (Path file : files) {
            try {
                for (RoleDefinition role : read(file, errors)) {
                    if (definitions.containsKey(role.id())) {
                        errors.add(file.getFileName() + ": duplicate role id: " + role.id());
                        continue;
                    }
                    definitions.put(role.id(), role);
                }
            } catch (IOException | IllegalArgumentException e) {
                errors.add(file.getFileName() + ": " + e.getMessage());
            }
        }
        return new LoadResult(definitions, errors, true);
    }

    private static List<Path> list(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (var stream = Files.list(folder)) {
            return stream.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(".conf"))
                    .filter(file -> !file.getFileName().toString().startsWith("_"))
                    .sorted()
                    .toList();
        }
    }

    /** The same file may be spelled differently (relative vs absolute paths). */
    private static boolean sameFile(Path a, Path b) {
        try {
            return Files.isSameFile(a, b);
        } catch (IOException e) {
            return a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize());
        }
    }

    private static List<RoleDefinition> read(Path file, List<String> errors) throws IOException {
        ConfigObject root = NpcDefinitionReader.parse(file, NpcDefinitionReader.Format.HOCON);
        if (root.get("roles") instanceof ConfigObject roles) {
            return legacy(file, roles, errors);
        }
        return List.of(role(text(root, "id"), root, true));
    }

    /**
     * The old single-file format {@code roles { king { name = ... } }} where the
     * entry key is the role ID. Each invalid entry is reported and skipped.
     */
    private static List<RoleDefinition> legacy(Path file, ConfigObject roles, List<String> errors) {
        var definitions = new ArrayList<RoleDefinition>();
        for (Map.Entry<String, ConfigValue> entry : roles.entrySet()) {
            try {
                if (!(entry.getValue() instanceof ConfigObject role)) {
                    throw new IllegalArgumentException("must be an object");
                }
                definitions.add(role(entry.getKey(), role, false));
            } catch (IllegalArgumentException e) {
                errors.add(file.getFileName() + ": roles." + entry.getKey() + ": " + e.getMessage());
            }
        }
        return definitions;
    }

    private static RoleDefinition role(String id, ConfigObject fields, boolean hasId) {
        for (String field : fields.keySet()) {
            if (!field.equals("name") && !field.equals("permissions") && !(hasId && field.equals("id"))) {
                throw new IllegalArgumentException("unknown field: " + field);
            }
        }
        String name = text(fields, "name");
        var permissions = new LinkedHashSet<String>();
        ConfigValue permissionsValue = fields.get("permissions");
        if (permissionsValue != null) {
            if (!(permissionsValue instanceof ConfigList list)) {
                throw new IllegalArgumentException("permissions must be a list");
            }
            for (ConfigValue element : list) {
                if (element.valueType() != ConfigValueType.STRING) {
                    throw new IllegalArgumentException("permissions must be text");
                }
                permissions.add((String) element.unwrapped());
            }
        }
        // RoleDefinition validates the ID pattern, non-blank name and permissions.
        return new RoleDefinition(id, name, permissions);
    }

    private static String text(ConfigObject root, String key) {
        ConfigValue value = root.get(key);
        if (value == null || value.valueType() != ConfigValueType.STRING) {
            throw new IllegalArgumentException(key + " is required text");
        }
        return (String) value.unwrapped();
    }
}
