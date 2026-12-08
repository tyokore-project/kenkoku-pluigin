package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.command.CommandSender;

/**
 * Arguments of the direct teleport: /ptp &lt;point&gt; [fee] [player].
 * The fee and the target player are operator-only, so a player cannot pick a
 * fee to bypass permissions or the balance check.
 */
public final class TeleportArguments {
    public static final long MAX_FEE = 1_000_000;
    public static final String PERMISSION = "kenkoku.point.admin";

    public record Parsed(StoredPoint point, long fee, String target) {}

    private TeleportArguments() {}

    public static Parsed parse(CommandSender sender, String[] args, TeleportPointRepository points)
            throws SQLException {
        if (args.length < 1 || args.length > 3) throw new IllegalArgumentException();
        boolean admin = sender.hasPermission(PERMISSION);
        if (args.length > 1 && !admin) {
            throw new IllegalArgumentException("料金や対象者を指定できるのは運営だけです");
        }
        long fee = TeleportService.DEFAULT_FEE;
        if (args.length > 1) {
            fee = Long.parseLong(args[1]);
            if (fee < 0 || fee > MAX_FEE) {
                throw new IllegalArgumentException("料金は 0〜" + MAX_FEE + " の範囲で指定してください");
            }
        }
        String target = args.length > 2 ? args[2] : null;
        StoredPoint point = points.find(args[0]).orElseThrow(
                () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + args[0]));
        return new Parsed(point, fee, target);
    }
}
