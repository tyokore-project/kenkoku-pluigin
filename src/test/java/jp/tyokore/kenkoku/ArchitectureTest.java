package jp.tyokore.kenkoku;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArchitectureTest {
    @Test void keepsLayerFirstPackagesAndDependencyBoundaries() throws Exception {
        String basePackage = "jp.tyokore.kenkoku";
        Path root = Path.of("src/main/java/jp/tyokore/kenkoku");
        var allowed = Map.of(
                "domain", Set.of("domain"),
                "infrastructure", Set.of("domain", "infrastructure"),
                "application", Set.of("domain", "infrastructure", "application"),
                "presentation", Set.of("domain", "infrastructure", "application", "presentation"));
        var references = Pattern.compile("\\bjp\\.tyokore\\.kenkoku\\.[\\w.]+");
        var violations = new ArrayList<String>();
        try (var files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Path relative = root.relativize(file);
                if (relative.toString().equals("KenkokuPlugin.java")) continue;
                String layer = relative.getName(0).toString();
                String source = Files.readString(file);
                if (relative.getNameCount() < 3 || !allowed.containsKey(layer)) {
                    violations.add(relative + ": expected layer/feature/Class.java");
                    continue;
                }
                String expectedPackage = basePackage + "." + relative.getParent().toString().replace(java.io.File.separatorChar, '.');
                if (!source.startsWith("package " + expectedPackage + ";")) violations.add(relative + ": package mismatch");
                var matcher = references.matcher(source);
                while (matcher.find()) {
                    String dependency = matcher.group();
                    String dependencyLayer = dependency.substring(basePackage.length() + 1).split("\\.")[0];
                    if (!allowed.get(layer).contains(dependencyLayer)) violations.add(relative + ": forbidden dependency " + dependency);
                    if (layer.equals("application") && dependency.startsWith(basePackage + ".infrastructure.storage.")) {
                        violations.add(relative + ": services must use repositories rather than storage connections");
                    }
                }
                if (layer.equals("domain") && Pattern.compile("\\b(?:org\\.|io\\.|net\\.|java\\.sql\\.)").matcher(source).find()) {
                    violations.add(relative + ": domain must use only JDK model and validation types");
                }
                if (layer.equals("application") && (source.contains(".prepareStatement(") || source.contains(".createStatement("))) {
                    violations.add(relative + ": SQL belongs in infrastructure repositories");
                }
            }
        }
        assertTrue(violations.isEmpty(), String.join("\n", violations));
    }
}
