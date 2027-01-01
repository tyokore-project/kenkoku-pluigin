package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.*;
import java.util.function.IntConsumer;
import jp.tyokore.kenkoku.application.country.CountryInvitationService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.domain.country.CountryInvitation;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog.Entry;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog.Screen;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public record CountryMenu(CountryRepository countries, NationalityRepository members,
                          CountryInvitationService invites, RoleService roles, NpcDialog dialogs) {
    private static final int PAGE = 5;
    private enum Tab { 国民, 招待候補, 保留中の招待 }

    @FunctionalInterface
    private interface Query { void run() throws SQLException; }

    private void run(Player player, Query query) {
        try {
            query.run();
        } catch (SQLException failure) {
            Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Country menu failed", failure);
            player.sendMessage(GameError.component("国の情報を確認できません。操作結果を運営に確認してください。"));
        }
    }

    public void open(Player player) {
        run(player, () -> {
            var list = countries.all().stream().filter(c -> c.kings().contains(player.getUniqueId())).toList();
            if (list.isEmpty()) player.sendMessage("管理できる国がありません。");
            else if (list.size() == 1) manage(player, list.getFirst(), Tab.国民, 0);
            else choose(player, list, 0);
        });
    }

    private void choose(Player player, List<Country> list, int page) throws SQLException {
        int total = NpcDialog.pages(list.size(), 3);
        var rows = new ArrayList<Entry>();
        for (var country : list.stream().skip(page*3L).limit(3).toList()) {
            rows.add(new Entry(country.name() + "　国民 " + members.members(country.id()).size() + "人",
                    () -> manage(player, country, Tab.国民, 0)));
        }
        NpcDialog.navigation(rows, page, total, i -> run(player, () -> choose(player, list, i)));
        dialogs.show(player, Screen.COUNTRIES, "管理する国の選択",
                Component.text("管理する国を選んでください　" + (page+1) + " / " + total), null, rows, 1);
    }

    private boolean authorized(Player player, Country country) throws SQLException {
        if (countries.find(country.id()).filter(c -> c.name().equals(country.name())
                && c.kings().contains(player.getUniqueId())).isPresent()) return true;
        player.sendMessage(GameError.component("管理権限か国名が変わりました。国を選び直してください。"));
        return false;
    }

    private void manage(Player player, Country country, Tab tab, int requested) {
        run(player, () -> {
            if (!authorized(player, country)) return;
            var rows = new ArrayList<Entry>();
            for (var choice : Tab.values()) {
                var label = Component.text(choice.name());
                rows.add(new Entry(choice == tab ? label.color(NpcDialog.GOLD) : label, Component.empty(),
                        () -> manage(player, country, choice, 0), NpcDialog.Slot.TAB, null));
            }
            var lines = new ArrayList<String>();
            var actions = new ArrayList<Entry>();
            switch (tab) {
                case 国民 -> {
                    for (var id : members.members(country.id())) {
                        var person = Bukkit.getOfflinePlayer(id);
                        var titles = roles.rolesOf(id).stream().sorted()
                                .map(key -> roles.find(key).map(role -> role.name()).orElse("役職不明")).toList();
                        lines.add(name(id) + "　" + (person.isOnline() ? "オンライン" : "オフライン")
                                + " / " + (titles.isEmpty() ? "なし" : String.join("・", titles)));
                    }
                }
                case 招待候補 -> {
                    var pending = new HashSet<UUID>();
                    for (var invitation : invites.pendingForCountry(country.id(), System.currentTimeMillis()))
                        pending.add(invitation.invitee());
                    var memberships = members.memberships();
                    for (var target : Bukkit.getOnlinePlayers().stream().sorted(Comparator.comparing(Player::getName)).toList()) {
                        var id = target.getUniqueId();
                        if (pending.contains(id) || memberships.containsKey(id)) continue;
                        actions.add(new Entry(target.getName() + "　招待する", () -> run(player, () -> {
                            if (!authorized(player, country)) return;
                            long now = System.currentTimeMillis();
                            if (!target.isOnline() || members.countryOf(id).isPresent()
                                    || invites.pendingForCountry(country.id(), now).stream().anyMatch(v -> v.invitee().equals(id))) {
                                player.sendMessage(GameError.component("招待候補が変わりました。一覧を確認してください。"));
                            } else if (invites.invite(country.id(), id, player.getUniqueId(), now)
                                    == CountryInvitationService.InviteResult.INVITED) {
                                player.sendMessage(target.getName() + " を招待しました。");
                                target.sendMessage(country.name() + " から招待が届きました。");
                                inbox(target);
                            } else player.sendMessage(GameError.component("招待できません。所属を確認してください。"));
                            manage(player, country, tab, requested);
                        })));
                    }
                }
                case 保留中の招待 -> {
                    for (var invitation : invites.pendingForCountry(country.id(), System.currentTimeMillis()))
                        lines.add(name(invitation.invitee()) + "　招待者 " + name(invitation.inviter())
                                + "　期限 " + String.format("%tF %<tR", invitation.expiresAt()));
                }
            }
            var body = page(rows, lines, actions, requested, tab.name(), i -> manage(player, country, tab, i));
            if (countries.all().stream().filter(c -> c.kings().contains(player.getUniqueId())).limit(2).count() > 1)
                rows.add(new Entry(NpcDialog.Slot.BACK, "戻る", () -> open(player)));
            dialogs.show(player, Screen.MANAGE, country.name() + "・国管理", body, null, rows, 1);
        });
    }

    private Component page(List<Entry> rows, List<String> lines, List<Entry> actions, int requested,
                           String label, IntConsumer move) {
        int size = lines.size() + actions.size();
        int total = NpcDialog.pages(size, PAGE);
        int page = Math.min(requested, total-1);
        String header = label + "　" + (page+1) + " / " + total;
        if (size == 0) header += "\n" + label + "はありません。";
        actions.stream().skip(page*PAGE).limit(PAGE).forEach(rows::add);
        NpcDialog.navigation(rows, page, total, move);
        return Component.text(header + "\n" + String.join("\n", lines.stream().skip(page*PAGE).limit(PAGE).toList()));
    }

    private String name(UUID id) {
        return Objects.requireNonNullElse(Bukkit.getOfflinePlayer(id).getName(), "名前不明");
    }

    public void inbox(Player player) { inbox(player, 0); }

    private void inbox(Player player, int page) {
        run(player, () -> {
            var actions = new ArrayList<Entry>();
            for (var invitation : invites.pending(player.getUniqueId(), System.currentTimeMillis())) {
                var country = countries.find(invitation.countryId());
                if (country.isEmpty()) continue;
                var label = country.get().name() + "　招待者 " + name(invitation.inviter());
                actions.add(new Entry(label, () -> answer(player, invitation, country.get().name(), label, page)));
            }
            var rows = new ArrayList<Entry>();
            var body = page(rows, List.of(), actions, page, "未回答の招待", i -> inbox(player, i));
            dialogs.show(player, Screen.INBOX, "受け取った招待一覧", body, null, rows, 1);
        });
    }

    private void answer(Player player, CountryInvitation invitation, String country, String label, int page) {
        var rows = new ArrayList<Entry>();
        for (boolean accept : List.of(true, false)) {
            rows.add(new Entry(accept ? "承認" : "拒否", () -> run(player, () -> {
                long now = System.currentTimeMillis();
                var id = player.getUniqueId();
                int key = invitation.countryId();
                boolean valid = invites.pending(id, now).contains(invitation)
                        && countries.find(key).filter(c -> c.name().equals(country)).isPresent();
                if (valid && (accept ? invites.accept(id, key, now) == CountryInvitation.AcceptResult.ACCEPTED
                        : invites.deny(id, key))) {
                    player.sendMessage(accept ? CountryJoinNotice.accepted(countries, members, player, key)
                            : country + " の招待を拒否しました。");
                } else player.sendMessage(GameError.component("回答できません。招待期限と所属を確認してください。"));
                inbox(player, page);
            })));
        }
        rows.add(new Entry(NpcDialog.Slot.BACK, "戻る", () -> inbox(player, page)));
        dialogs.show(player, Screen.ANSWER, "招待への回答", Component.text(label + "\nこの国に参加しますか？"),
                null, rows, 3);
    }
}
