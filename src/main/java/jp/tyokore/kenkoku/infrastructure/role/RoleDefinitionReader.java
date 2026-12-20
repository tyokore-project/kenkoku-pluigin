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
        } catch (IOException e) {
            errors.add(directory.getFileName() + ": " + e.getMessage());
            return new LoadResult(Map.of(), errors, false);
        }
        var definitions = new LinkedHashMap<String, RoleDefinition>();
        for (Path file : files) {
            try {
                var role = read(file);
                if (definitions.containsKey(role.id())) {
                    errors.add(file.getFileName() + ": duplicate role id: " + role.id());
                    continue;
                }
                definitions.put(role.id(), role);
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

    private static RoleDefinition read(Path file) throws IOException {
        ConfigObject root = NpcDefinitionReader.parse(file, NpcDefinitionReader.Format.HOCON);
        for (String field : root.keySet()) {
            if (!field.equals("id") && !field.equals("name") && !field.equals("permissions")) {
                throw new IllegalArgumentException("unknown field: " + field);
            }
        }
        String id = text(root, "id");
        String name = text(root, "name");
        var permissions = new LinkedHashSet<String>();
        ConfigValue permissionsValue = root.get("permissions");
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
