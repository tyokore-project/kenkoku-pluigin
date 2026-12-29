package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.command.CommandSender;

/**
 * Arguments of the direct teleport: /ptp &lt;point&gt; [player] [fee].
 * The target player and the fee are operator-only, so a player cannot pick a
 * fee to bypass permissions or the balance check.
 */
public final class TeleportArguments {
    public static final long MAX_FEE = 1_000_000;
    public static final String PERMISSION = "kenkoku.point.admin";

    /** {@code fee} is null when the distance pricing decides the fee. */
    public record Parsed(StoredPoint point, Long fee, String target) {}

    private TeleportArguments() {}

    static String label(String name) {
        return name.contains(" ") || name.startsWith("「") || name.equals("remove") ? "「" + name + "」" : name;
    }

    static int closingIndex(String[] args) {
        for (int i = 0; i < args.length; i++) if (args[i].endsWith("」")) return i;
        return -1;
    }

    static String unquote(String name) {
        if (!name.startsWith("「")) return name;
        if (!name.endsWith("」") || name.length() < 3) throw new IllegalArgumentException();
        return name.substring(1, name.length() - 1);
    }

    public static Parsed parse(CommandSender sender, String[] args, TeleportPointRepository points)
            throws SQLException {
        if (args.length == 0) throw new IllegalArgumentException();
        boolean admin = sender.hasPermission(PERMISSION);
        StoredPoint point = null;
        int end = args.length;
        boolean quoted = args[0].startsWith("「");
        for (int i = args.length; i >= Math.max(1, args.length - (admin ? 2 : 0)); i--) {
            if (quoted && i != closingIndex(args) + 1) continue;
            var match = points.find(unquote(String.join(" ", java.util.Arrays.copyOf(args, i))));
            if (match.isEmpty()) continue;
            if (point != null) throw new IllegalArgumentException("ポイント名と対象者を一意に特定できません。");
            point = match.get();
            end = i;
        }
        if (point == null) throw new IllegalArgumentException("そのポイントは見つかりませんでした: " + String.join(" ", args));
        String target = end < args.length ? args[end] : null;
        Long fee = null;
        if (args.length == end + 2) {
            fee = Long.parseLong(args[end + 1]);
            if (fee < 0 || fee > MAX_FEE) {
                throw new IllegalArgumentException("料金は 0〜" + MAX_FEE + " の範囲で指定してください");
            }
        }
        return new Parsed(point, fee, target);
    }
}
