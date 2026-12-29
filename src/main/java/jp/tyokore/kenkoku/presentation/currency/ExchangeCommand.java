package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.io.IOException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Quote;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Reserve;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.presentation.command.ScopeNames;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** Currency administration, reserve transfers and player exchange for /kfx. */
public final class ExchangeCommand implements TabExecutor, Listener {
    private static final List<String> ACTIONS = List.of(
            "list", "create", "edit", "delete", "propose", "approve",
            "reserve", "deposit", "withdraw", "quote", "exchange", "export");
    private static final String APPROVE_PERMISSION = "kenkoku.exchange.approve";
    private static final long CONFIRM_NANOS = 30_000_000_000L;

    private record PendingQuote(Quote quote, long started) {}
    private record PendingDelete(Coin coin, long started) {}
    private record CreateInput(Target org, String currency) {}
    private record EditInput(String name, Coin coin) {}
    private record CoinPair(Coin from, Coin to) {}

    private final Exchange exchange;
    private final CasteRepository memberships;
    private final Logger logger;
    private final Map<UUID, PendingQuote> pendingQuotes = new HashMap<>();
    private final Map<UUID, PendingDelete> pendingDeletes = new HashMap<>();

    private final String goldUnit;
    private final Path folder;

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID actor = event.getPlayer().getUniqueId();
        pendingQuotes.remove(actor);
        pendingDeletes.remove(actor);
    }

    public ExchangeCommand(Exchange exchange, CasteRepository memberships, Logger logger, String goldUnit, Path folder) {
        this.goldUnit = goldUnit;
        this.folder = folder;
        this.exchange = exchange;
        this.memberships = memberships;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        if (args.length == 0 || !ACTIONS.contains(args[0])) return false;
        UUID actor = player.getUniqueId();
        try {
            switch (args[0]) {
                case "export" -> {
                    if (args.length != 1) return false;
                    if (!player.hasPermission(APPROVE_PERMISSION)) throw new IllegalArgumentException("権限がありません。");
                    exportRates(coins(actor));
                    player.sendMessage("§a承認済みレートを exchange-rates.yml に出力しました。");
                }
                case "list" -> {
                    if (args.length > 2) return false;
                    var rows = coins(actor).stream().map(this::row).toList();
                    CommandList.page(player, "通貨一覧", rows, args.length == 2 ? args[1] : "1", "/kfx list");
                }
                case "create" -> {
                    if (args.length < 4) return false;
                    var input = parseCreate(actor, args);
                    exchange.create(actor, input.org().id(), input.currency(), args[1]);
                    player.sendMessage("§a通貨「" + input.currency() + "」を作成しました。");
                }
                case "edit" -> {
                    if (args.length < 4) return false;
                    var input = parseEdit(actor, args);
                    requireManagerIfKnown(actor, input.coin());
                    exchange.edit(actor, input.coin(), input.name(), args[1]);
                    player.sendMessage("§a通貨「" + input.name() + "」に変更しました。");
                }
                case "delete" -> {
                    if (args.length < 2) return false;
                    delete(player, actor, args);
                }
                case "propose" -> {
                    if (args.length < 4) return false;
                    long gold = parsePositive(args[1]);
                    long units = parsePositive(args[2]);
                    Coin coin = resolveCoin(coins(actor), ScopeNames.join(args, 3, args.length));
                    requireManagerIfKnown(actor, coin);
                    exchange.propose(actor, coin, gold, units);
                    player.sendMessage("§a通貨「" + coin.name() + "」のレート提案を登録しました。（"
                            + gold + " " + goldUnit + " = " + units + " " + unitLabel(coin) + "）");
                }
                case "approve" -> {
                    if (args.length < 4) return false;
                    approve(player, actor, args);
                }
                case "reserve" -> {
                    if (args.length < 2) return false;
                    Target org = resolveOrg(actor, ScopeNames.join(args, 1, args.length), false);
                    Reserve reserve = exchange.reserve(actor, org.id());
                    player.sendMessage("§6" + orgPrefix(org) + "準備金は 入金済み " + reserve.deposited()
                            + " " + goldUnit + "、ロック中 " + reserve.locked() + " " + goldUnit + " です。");
                }
                case "deposit", "withdraw" -> {
                    if (args.length < 3) return false;
                    boolean deposit = args[0].equals("deposit");
                    long amount = parsePositive(args[1]);
                    Target org = resolveOrg(actor, ScopeNames.join(args, 2, args.length), !deposit);
                    Reserve reserve = exchange.transfer(actor, org.id(), amount, deposit);
                    player.sendMessage("§a" + orgPrefix(org) + "準備金" + (deposit ? "に " : "から ")
                            + amount + " " + goldUnit + " " + (deposit ? "入金" : "出金") + "しました。"
                            + "入金済みは " + reserve.deposited() + " " + goldUnit + "、ロック中は " + reserve.locked() + " " + goldUnit + " です。");
                }
                case "quote" -> {
                    if (args.length < 4) return false;
                    long amount = parsePositive(args[1]);
                    CoinPair pair = requirePair(pairCandidates(coins(actor), args, 2, args.length));
                    Quote quote = exchange.quote(pair.from(), pair.to(), amount);
                    pendingQuotes.put(actor, new PendingQuote(quote, System.nanoTime()));
                    showQuote(player, quote);
                }
                case "exchange" -> {
                    if (args.length < 4) return false;
                    exchangeCoin(player, actor, args);
                }
                default -> { return false; }
            }
        } catch (IllegalArgumentException invalid) {
            player.sendMessage(GameError.format(invalid.getMessage()));
        } catch (JdbcStore.UncertainTransactionException uncertain) {
            logger.log(Level.SEVERE, "Exchange outcome unknown for " + actor + " " + String.join(" ", args), uncertain);
            player.sendMessage(GameError.format("処理結果が未確定です。再実行せず運営に確認してください。"));
        } catch (IOException failure) {
            logger.log(Level.SEVERE, "Rate export failed", failure);
            player.sendMessage(GameError.format("レートを書き出せませんでした。"));
        } catch (SQLException failure) {
            logger.log(Level.SEVERE, "Exchange operation failed", failure);
            player.sendMessage(GameError.format("処理に失敗しました。結果が不明な場合は再実行せず運営に確認してください。"));
        }
        return true;
    }

    private void exportRates(List<Coin> coins) throws IOException {
        var yaml = new YamlConfiguration();
        yaml.set("common-unit", goldUnit);
        yaml.set("rates", coins.stream().filter(c -> c.org() != null && c.gold() > 0)
                .map(c -> Map.of("name", c.name(), "unit", c.unit(), "gold", c.gold(), "units", c.units())).toList());
        var temp = Files.createTempFile(folder, "exchange-", ".tmp");
        try {
            Files.writeString(temp, yaml.saveToString());
            Files.move(temp, folder.resolve("exchange-rates.yml"), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void approve(Player player, UUID actor, String[] args) throws SQLException {
        if (!player.hasPermission(APPROVE_PERMISSION)) {
            player.sendMessage(GameError.format("権限がありません。"));
            return;
        }
        long gold = parsePositive(args[1]);
        long units = parsePositive(args[2]);
        Coin coin = resolveCoin(coins(actor), ScopeNames.join(args, 3, args.length));
        if (coin.proposedGold() != gold || coin.proposedUnits() != units) {
            throw new IllegalArgumentException("提案されたレートと一致しません。現在の提案を確認してください。");
        }
        exchange.approve(actor, coin);
        player.sendMessage("§a通貨「" + coin.name() + "」のレート提案を承認しました。");
    }

    private void delete(Player player, UUID actor, String[] args) throws SQLException {
        var all = coins(actor);
        String full = ScopeNames.join(args, 1, args.length);
        List<Coin> matches = matchesByName(all, full);
        Coin coin;
        boolean explicitConfirm = false;
        if (matches.size() > 1) {
            throw new IllegalArgumentException("同名の通貨があります。補完から選び直してください。");
        } else if (matches.size() == 1) {
            coin = matches.get(0);
        } else if (args.length >= 3 && args[args.length - 1].equalsIgnoreCase("confirm")) {
            explicitConfirm = true;
            coin = resolveCoin(all, ScopeNames.join(args, 1, args.length - 1));
        } else {
            throw new IllegalArgumentException("通貨が見つかりません。補完から選び直してください。");
        }
        requireManagerIfKnown(actor, coin);
        long now = System.nanoTime();
        PendingDelete pending = pendingDeletes.get(actor);
        boolean pendingMatches = pending != null && now - pending.started() < CONFIRM_NANOS
                && pending.coin().equals(coin);
        if (pendingMatches) {
            pendingDeletes.remove(actor);
            exchange.delete(actor, coin);
            player.sendMessage("§a通貨「" + coin.name() + "」を削除しました。");
        } else if (explicitConfirm) {
            pendingDeletes.remove(actor);
            throw new IllegalArgumentException("先に /kfx delete <通貨名> で削除を確認してください。");
        } else {
            pendingDeletes.put(actor, new PendingDelete(coin, now));
            player.sendMessage("§e通貨「" + coin.name() + "」を削除します。30秒以内に再確認してください。"
                    + " /kfx delete " + coin.name() + " confirm");
        }
    }

    private void exchangeCoin(Player player, UUID actor, String[] args) throws SQLException {
        long amount = parsePositive(args[1]);
        var all = coins(actor);
        var candidates = pairCandidates(all, args, 2, args.length);
        boolean explicitConfirm = false;
        if (candidates.isEmpty() && args.length >= 5
                && args[args.length - 1].equalsIgnoreCase("confirm")) {
            explicitConfirm = true;
            candidates = pairCandidates(all, args, 2, args.length - 1);
        }
        CoinPair pair = requirePair(candidates);
        Quote fresh = exchange.quote(pair.from(), pair.to(), amount);
        long now = System.nanoTime();
        PendingQuote pending = pendingQuotes.get(actor);
        boolean pendingValid = pending != null && now - pending.started() < CONFIRM_NANOS;
        if (pendingValid && pending.quote().equals(fresh)) {
            pendingQuotes.remove(actor);
            exchange.exchange(actor, fresh);
            player.sendMessage("§a交換しました：" + fresh.amount() + " " + fresh.from().name() + "（" + unitLabel(fresh.from()) + "）"
                    + " → " + fresh.received() + " " + fresh.to().name() + "（" + unitLabel(fresh.to()) + "）"
                    + "（" + fresh.gold() + " " + goldUnit + "相当）");
        } else if (explicitConfirm) {
            pendingQuotes.remove(actor);
            throw new IllegalArgumentException(
                    "先に /kfx quote <金額> <元通貨名> <先通貨名> で見積もりを確認してください。");
        } else if (pendingValid) {
            pendingQuotes.put(actor, new PendingQuote(fresh, now));
            player.sendMessage(GameError.format("見積が変わりました。新しい見積もりを確認してください。"));
            showQuote(player, fresh);
        } else {
            pendingQuotes.put(actor, new PendingQuote(fresh, now));
            showQuote(player, fresh);
        }
    }

    private void showQuote(Player player, Quote quote) {
        player.sendMessage("§e交換見積もり: " + quote.amount() + " " + quote.from().name() + "（" + unitLabel(quote.from()) + "）"
                + " → " + quote.received() + " " + quote.to().name() + "（" + unitLabel(quote.to()) + "）"
                + "（" + quote.gold() + " " + goldUnit + "相当）");
        player.sendMessage("§eこの内容で確定する場合は /kfx exchange " + quote.amount() + " "
                + quote.from().name() + " " + quote.to().name() + " を実行してください。");
    }

    private CreateInput parseCreate(UUID actor, String[] args) throws SQLException {
        var visible = ScopeNames.labels(targets(actor));
        Map<String, CreateInput> found = new LinkedHashMap<>();
        boolean ambiguous = false;
        for (int start = 3; start < args.length; start++) {
            String currency = ScopeNames.join(args, 2, start);
            String orgInput = ScopeNames.join(args, start, args.length);
            if (currency.isBlank() || orgInput.isBlank()) continue;
            var matched = visible.stream().filter(t -> t.name().equalsIgnoreCase(orgInput)).toList();
            if (matched.size() > 1) {
                ambiguous = true;
            } else if (matched.size() == 1) {
                var target = matched.get(0);
                found.putIfAbsent(key(target.id()) + "\0" + key(currency),
                        new CreateInput(target, currency));
            }
        }
        if (ambiguous || found.size() > 1) {
            throw new IllegalArgumentException("通貨名と組織名を一意に特定できません。補完から選び直してください。");
        }
        if (found.isEmpty()) {
            throw new IllegalArgumentException("組織が見つかりません。補完から選び直してください。");
        }
        var chosen = found.values().iterator().next();
        if (!chosen.org().manager()) {
            throw new IllegalArgumentException("権限がありません。");
        }
        return chosen;
    }

    private EditInput parseEdit(UUID actor, String[] args) throws SQLException {
        var all = coins(actor);
        Map<String, EditInput> found = new LinkedHashMap<>();
        for (int start = 3; start < args.length; start++) {
            String name = ScopeNames.join(args, 2, start);
            if (name.isBlank()) continue;
            for (Coin coin : matchesByName(all, ScopeNames.join(args, start, args.length))) {
                found.putIfAbsent(key(coin.id()) + "\0" + key(name), new EditInput(name, coin));
            }
        }
        if (found.size() > 1) {
            throw new IllegalArgumentException("新しい通貨名と通貨名を一意に特定できません。補完から選び直してください。");
        }
        if (found.isEmpty()) {
            throw new IllegalArgumentException("通貨が見つかりません。補完から選び直してください。");
        }
        return found.values().iterator().next();
    }

    private static List<CoinPair> pairCandidates(List<Coin> all, String[] args, int start, int end) {
        Map<String, CoinPair> found = new LinkedHashMap<>();
        for (int split = start + 1; split < end; split++) {
            String fromInput = ScopeNames.join(args, start, split);
            String toInput = ScopeNames.join(args, split, end);
            if (fromInput.isBlank() || toInput.isBlank()) continue;
            for (Coin from : matchesByName(all, fromInput)) {
                for (Coin to : matchesByName(all, toInput)) {
                    found.putIfAbsent(from.id() + "\0" + to.id(), new CoinPair(from, to));
                }
            }
        }
        return List.copyOf(found.values());
    }

    private static CoinPair requirePair(List<CoinPair> candidates) {
        if (candidates.size() > 1) {
            throw new IllegalArgumentException("元通貨名と先通貨名を一意に特定できません。補完から選び直してください。");
        }
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("通貨が見つかりません。補完から選び直してください。");
        }
        return candidates.get(0);
    }

    private Target resolveOrg(UUID actor, String input, boolean managerOnly) throws SQLException {
        var visible = ScopeNames.labels(targets(actor));
        var matched = visible.stream()
                .filter(t -> t.name().equalsIgnoreCase(input)).toList();
        if (matched.size() > 1) {
            throw new IllegalArgumentException("同名の候補があります。補完から選び直してください。");
        }
        if (matched.size() == 1) {
            var target = matched.get(0);
            if (managerOnly && !target.manager()) {
                throw new IllegalArgumentException("権限がありません。");
            }
            return target;
        }
        throw new IllegalArgumentException("組織が見つかりません。補完から選び直してください。");
    }

    private void requireManagerIfKnown(UUID actor, Coin coin) throws SQLException {
        if (coin.org() == null) return;
        for (Target target : targets(actor)) {
            if (target.id().equalsIgnoreCase(coin.org())) {
                if (!target.manager()) throw new IllegalArgumentException("権限がありません。");
                return;
            }
        }
    }

    private static Coin resolveCoin(List<Coin> all, String name) {
        var matched = matchesByName(all, name);
        if (matched.size() > 1) {
            throw new IllegalArgumentException("同名の通貨があります。補完から選び直してください。");
        }
        if (matched.isEmpty()) {
            throw new IllegalArgumentException("通貨が見つかりません。補完から選び直してください。");
        }
        return matched.get(0);
    }

    private static List<Coin> matchesByName(List<Coin> all, String name) {
        return all.stream().filter(c -> c.name() != null && c.name().equalsIgnoreCase(name)).toList();
    }

    private String row(Coin coin) {
        String unit = unitLabel(coin);
        String rate = coin.gold() == 0 && coin.units() == 0
                ? "レート未設定"
                : coin.gold() + " " + goldUnit + " = " + coin.units() + " " + unit;
        String proposed = coin.proposedGold() == 0 && coin.proposedUnits() == 0
                ? ""
                : "、提案レート " + coin.proposedGold() + " " + goldUnit + " = " + coin.proposedUnits() + " " + unit;
        return coin.name() + " 残高 " + coin.balance() + " " + unit + "、" + rate + proposed;
    }

    private static String unitLabel(Coin coin) {
        return coin.unit() != null && !coin.unit().isBlank() ? coin.unit() : coin.name();
    }

    private static String orgPrefix(Target org) {
        return "名前不明".equals(org.name()) ? "" : org.name() + "の";
    }

    private static long parsePositive(String token) {
        try {
            long amount = AmountValidator.parse(token);
            if (amount <= 0) throw new IllegalArgumentException("正の整数");
            return amount;
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("金額は1〜" + Long.MAX_VALUE + "の整数で指定してください。");
        }
    }

    private List<Coin> coins(UUID actor) throws SQLException {
        var result = exchange.list(actor);
        return result == null ? List.of() : result;
    }

    private List<Target> targets(UUID actor) throws SQLException {
        var result = memberships.targets(actor);
        return result == null ? List.of() : result;
    }

    private List<Target> labeledTargets(UUID actor) throws SQLException {
        return ScopeNames.labels(targets(actor));
    }

    private List<Target> managerTargets(UUID actor) throws SQLException {
        return labeledTargets(actor).stream().filter(Target::manager).toList();
    }

    private List<Coin> managerCoins(UUID actor) throws SQLException {
        Set<String> managerIds = new LinkedHashSet<>();
        for (Target target : targets(actor)) {
            if (target.manager()) managerIds.add(key(target.id()));
        }
        return coins(actor).stream()
                .filter(c -> c.org() != null && managerIds.contains(key(c.org()))).toList();
    }

    private static String key(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        UUID actor = player.getUniqueId();
        try {
            if (args.length == 1) return subcommandCompletions(player, actor, args[0]);
            String action = args[0];
            if (!ACTIONS.contains(action)) return List.of();
            return switch (action) {
                case "list" -> args.length != 2 ? List.of() : CommandCompletions.filter(
                        java.util.stream.IntStream.rangeClosed(1, (coins(actor).size() + 9) / 10)
                                .mapToObj(Integer::toString).toList(), args[1]);
                case "create" -> createCompletions(actor, args);
                case "edit" -> editCompletions(actor, args);
                case "delete" -> deleteCompletions(player, actor, args);
                case "propose" -> args.length < 4 ? List.of()
                        : completeNames(managerCoins(actor).stream().map(Coin::name).toList(), args, 3);
                case "approve" -> approveCompletions(player, actor, args);
                case "reserve" -> ScopeNames.complete(labeledTargets(actor), args, 1);
                case "deposit" -> args.length < 3 ? List.of()
                        : ScopeNames.complete(labeledTargets(actor), args, 2);
                case "withdraw" -> args.length < 3 ? List.of()
                        : ScopeNames.complete(managerTargets(actor), args, 2);
                case "quote", "exchange" -> quoteCompletions(actor, args);
                default -> List.of();
            };
        } catch (SQLException | IllegalArgumentException failure) {
            logger.log(Level.WARNING, "Cannot load exchange completions", failure);
            return List.of();
        }
    }

    private List<String> subcommandCompletions(Player player, UUID actor, String prefix) throws SQLException {
        var membershipList = targets(actor);
        boolean member = !membershipList.isEmpty();
        boolean manager = membershipList.stream().anyMatch(Target::manager);
        var candidates = new ArrayList<String>();
        candidates.add("list");
        if (manager) candidates.addAll(List.of("create", "edit", "delete", "propose"));
        if (player.hasPermission(APPROVE_PERMISSION)) candidates.addAll(List.of("approve", "export"));
        if (member) candidates.addAll(List.of("reserve", "deposit"));
        if (manager) candidates.add("withdraw");
        candidates.add("quote");
        candidates.add("exchange");
        return CommandCompletions.filter(candidates, prefix);
    }

    private List<String> createCompletions(UUID actor, String[] args) throws SQLException {
        if (args.length < 3) return List.of();
        var names = managerTargets(actor).stream().map(Target::name).toList();
        var result = new LinkedHashSet<String>();
        for (int start = 3; start < args.length; start++) {
            result.addAll(completeNames(names, args, start));
        }
        return List.copyOf(result);
    }

    private List<String> editCompletions(UUID actor, String[] args) throws SQLException {
        if (args.length < 3) return List.of();
        var names = managerCoins(actor).stream().map(Coin::name).toList();
        var result = new LinkedHashSet<String>();
        for (int start = 3; start < args.length; start++) {
            result.addAll(completeNames(names, args, start));
        }
        return List.copyOf(result);
    }

    private List<String> deleteCompletions(Player player, UUID actor, String[] args) throws SQLException {
        var result = new LinkedHashSet<>(completeNames(
                managerCoins(actor).stream().map(Coin::name).toList(), args, 1));
        PendingDelete pending = pendingDeletes.get(actor);
        if (pending != null && System.nanoTime() - pending.started() < CONFIRM_NANOS && args.length >= 3) {
            String pendingName = coins(actor).stream()
                    .filter(c -> c.equals(pending.coin())).map(Coin::name).findFirst().orElse(null);
            if (pendingName != null
                    && pendingName.equalsIgnoreCase(ScopeNames.join(args, 1, args.length - 1))) {
                result.addAll(CommandCompletions.filter(List.of("confirm"), args[args.length - 1]));
            }
        }
        return List.copyOf(result);
    }

    private List<String> approveCompletions(Player player, UUID actor, String[] args) throws SQLException {
        if (!player.hasPermission(APPROVE_PERMISSION) || args.length < 4) return List.of();
        long gold;
        long units;
        try {
            gold = parsePositive(args[1]);
            units = parsePositive(args[2]);
        } catch (IllegalArgumentException invalid) {
            return List.of();
        }
        long proposedGold = gold;
        long proposedUnits = units;
        var names = coins(actor).stream()
                .filter(c -> c.proposedGold() == proposedGold && c.proposedUnits() == proposedUnits)
                .map(Coin::name).toList();
        return completeNames(names, args, 3);
    }

    private List<String> quoteCompletions(UUID actor, String[] args) throws SQLException {
        if (args.length < 3) return List.of();
        var all = coins(actor).stream().filter(c -> c.gold() > 0).toList();
        var names = all.stream().map(Coin::name).toList();
        var result = new LinkedHashSet<>(completeNames(names, args, 2));
        for (int split = 3; split < args.length; split++) {
            var fromMatches = matchesByName(all, ScopeNames.join(args, 2, split));
            if (fromMatches.isEmpty()) continue;
            for (Coin from : fromMatches) {
                var toNames = all.stream().filter(c -> !c.id().equals(from.id()))
                        .map(Coin::name).toList();
                result.addAll(completeNames(toNames, args, split));
            }
        }
        return List.copyOf(result);
    }

    private static List<String> completeNames(List<String> names, String[] args, int start) {
        if (args.length <= start) return List.of();
        String prefix = ScopeNames.join(args, start, args.length);
        int consumed = prefix.length() - args[args.length - 1].length();
        var result = new LinkedHashSet<String>();
        for (String name : names) {
            if (name != null && name.regionMatches(true, 0, prefix, 0, prefix.length())) {
                result.add(name.substring(consumed));
            }
        }
        return List.copyOf(result);
    }
}
