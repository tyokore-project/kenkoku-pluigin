package jp.tyokore.kenkoku.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates the folders of the file-managed master data on startup and writes
 * their definitions. User-editable files are only created when missing; the
 * plugin-owned system item files are refreshed on every startup.
 * Files starting with '_' are skipped by the readers.
 */
public final class DefinitionFolders {
    /** {@code overwrite} keeps a plugin-owned file in sync with the shipped template. */
    public record Template(String folder, String file, boolean overwrite) {
        public Template(String folder, String file) {
            this(folder, file, false);
        }
    }

    public static final List<Template> TEMPLATES = List.of(
            new Template("npcs", "_example.conf"),
            new Template("trades", "_example.conf"),
            new Template("items", "_example.conf"),
            new Template("countries", "_example.conf"),
            new Template("roles", "_example.conf"),
            new Template("roles/system", "king.conf"),
            new Template("items/system-items", "wallet.conf", true),
            new Template("items/system-items", "banknote.conf", true),
            new Template("items/system-items", "npc_spawn_egg.conf", true));

    private DefinitionFolders() {}

    /** Creates the folders and writes each template when its file is missing. */
    public static List<Path> create(Path dataFolder) throws IOException {
        var folders = new ArrayList<Path>();
        for (Template template : TEMPLATES) {
            Path folder = Files.createDirectories(dataFolder.resolve(template.folder()));
            if (!folders.contains(folder)) folders.add(folder);
            Path file = folder.resolve(template.file());
            if (Files.exists(file) && !template.overwrite()) continue;
            try (InputStream source = DefinitionFolders.class.getResourceAsStream(
                    "/templates/" + template.folder() + "/" + template.file())) {
                if (source == null) throw new IOException("Missing template " + template.folder() + "/" + template.file());
                Files.copy(source, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return folders;
    }
}
