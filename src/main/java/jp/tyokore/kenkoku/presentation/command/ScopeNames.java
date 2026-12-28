package jp.tyokore.kenkoku.presentation.command;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;

/** Resolve only names the caller may see. Authorization still belongs to the operation. */
public final class ScopeNames {
    private ScopeNames() {}

    public static List<Target> labels(List<Target> visible) {
        var counts = visible.stream().collect(Collectors.groupingBy(t -> key(t.name()), Collectors.counting()));
        return visible.stream().map(t -> {
            String label = t.name();
            if (counts.get(key(label)) > 1 || legacy(label.split(" ", 2)[0]) || label.endsWith(" confirm") || label.startsWith("国:") || label.startsWith("組織:")) {
                label = (t.country() ? "国:" : "組織:") + label;
                if (!t.country() && (counts.get(key(t.name())) > 1 || label.endsWith(" confirm"))) label += "#" + t.id().substring(0, 8);
            }
            return new Target(t.id(), label, t.manager());
        }).toList();
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public static boolean legacy(String text) {
        return text.matches("[0-9]+|[a-fA-F0-9]{8}-(?:[a-fA-F0-9]{4}-){3}[a-fA-F0-9]{12}");
    }

    public static Target resolve(List<Target> targets, String input) {
        var matches = targets.stream().filter(t -> t.name().equalsIgnoreCase(input)
                || t.id().equalsIgnoreCase(input)).toList();
        if (matches.size() > 1) throw new IllegalArgumentException("同名の候補があります。補完から選び直してください。");
        if (matches.size() == 1) return matches.getFirst();
        if (legacy(input)) return new Target(input, "名前不明", false);
        throw new IllegalArgumentException("対象が見つかりません。補完から選び直してください。");
    }

    public static String join(String[] args, int start, int end) {
        return String.join(" ", Arrays.copyOfRange(args, start, end));
    }

    public static List<String> complete(List<Target> targets, String[] args, int start) {
        String prefix = join(args, start, args.length);
        int consumed = prefix.length() - args[args.length - 1].length();
        return targets.stream().map(Target::name)
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .map(name -> name.substring(consumed)).distinct().toList();
    }
}
