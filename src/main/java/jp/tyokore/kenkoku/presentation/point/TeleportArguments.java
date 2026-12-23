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

    public static Parsed parse(CommandSender sender, String[] args, TeleportPointRepository points)
            throws SQLException {
        if (args.length < 1 || args.length > 3) throw new IllegalArgumentException();
        boolean admin = sender.hasPermission(PERMISSION);
        if (args.length > 1 && !admin) {
            throw new IllegalArgumentException("料金や対象者を指定できるのは運営だけです");
        }
        String target = args.length > 1 ? args[1] : null;
        Long fee = null;
        if (args.length > 2) {
            fee = Long.parseLong(args[2]);
            if (fee < 0 || fee > MAX_FEE) {
                throw new IllegalArgumentException("料金は 0〜" + MAX_FEE + " の範囲で指定してください");
            }
        }
        StoredPoint point = points.find(args[0]).orElseThrow(
                () -> new IllegalArgumentException("そのポイントは見つかりませんでした: " + args[0]));
        return new Parsed(point, fee, target);
    }
}
