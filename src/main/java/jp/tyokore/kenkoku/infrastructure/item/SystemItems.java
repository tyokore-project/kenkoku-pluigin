package jp.tyokore.kenkoku.infrastructure.item;

import com.typesafe.config.Config;
import com.typesafe.config.ConfigFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/**
 * The items the plugin needs for its own systems (wallet, banknote, spawn egg,
 * invitation, country management book, trade ticket).
 * Their definitions are generated on first startup and read here. Missing
 * files keep the defaults, so the plugin always has usable items.
 */
public final class SystemItems {
    public record Definition(Material material, String name, List<String> lore) {
        public Definition {
            if (material == null) throw new IllegalArgumentException("material is required");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("name is required");
            lore = List.copyOf(lore);
        }

        /** Replaces {@code %key%} placeholders in the name and lore. */
        public String renderName(Map<String, String> values) {
            return render(name, values);
        }

        public List<String> renderLore(Map<String, String> values) {
            return lore.stream().map(line -> render(line, values)).toList();
        }
    }

    private static final Definition DEFAULT_WALLET =
            new Definition(Material.LEATHER_HORSE_ARMOR, "お財布", List.of());
    private static final Definition DEFAULT_BANKNOTE =
            new Definition(Material.PAPER, "%currency%:%value% %unit%", List.of("右クリック / タップで入金"));
    private static final Definition DEFAULT_SPAWN_EGG =
            new Definition(Material.VILLAGER_SPAWN_EGG, "NPC スポーンエッグ #%id%", List.of("右クリック / タップで配置"));
    private static final Definition DEFAULT_INVITATION =
            new Definition(Material.PAPER, "招待状", List.of("右クリック / タップで招待を確認"));
    private static final Definition DEFAULT_COUNTRY_MANAGEMENT =
            new Definition(Material.BOOK, "国管理の帳簿", List.of("右クリック / タップで国を管理"));
    private static final Definition DEFAULT_TRADE_TICKET =
            new Definition(Material.WANDERING_TRADER_SPAWN_EGG, "取引チケット", List.of());
    private static final Definition DEFAULT_TERRITORY_CLAIM =
            new Definition(Material.OAK_SIGN, "領土管理証", List.of("右クリック / タップで取得・放棄"));
    private static final Definition DEFAULT_GUEST_INVITATION =
            new Definition(Material.COMPASS, "ゲスト招待券", List.of("プレイヤーを右クリック / タップして招待"));
    private static final Definition DEFAULT_POINT_REGISTER =
            new Definition(Material.NAME_TAG, "ポイント登録券", List.of("右クリック / タップで現在地を登録"));
    private static Definition wallet = DEFAULT_WALLET;
    private static Definition banknote = DEFAULT_BANKNOTE;
    private static Definition spawnEgg = DEFAULT_SPAWN_EGG;
    private static Definition invitation = DEFAULT_INVITATION;
    private static Definition countryManagement = DEFAULT_COUNTRY_MANAGEMENT;
    private static Definition tradeTicket = DEFAULT_TRADE_TICKET;
    private static Definition territoryClaim = DEFAULT_TERRITORY_CLAIM;
    private static Definition guestInvitation = DEFAULT_GUEST_INVITATION;
    private static Definition pointRegister = DEFAULT_POINT_REGISTER;

    private SystemItems() {}

    public static void load(Path directory) throws IOException {
        // Read everything first so one bad file does not leave a mixed set.
        Definition walletDefinition = read(directory.resolve("wallet.conf"), DEFAULT_WALLET);
        Definition banknoteDefinition = read(directory.resolve("banknote.conf"), DEFAULT_BANKNOTE);
        Definition spawnEggDefinition = read(directory.resolve("npc_spawn_egg.conf"), DEFAULT_SPAWN_EGG);
        Definition invitationDefinition = read(directory.resolve("country_invitation.conf"), DEFAULT_INVITATION);
        Definition countryManagementDefinition = read(directory.resolve("country_management.conf"),
                DEFAULT_COUNTRY_MANAGEMENT);
        Definition tradeTicketDefinition = read(directory.resolve("trade_ticket.conf"), DEFAULT_TRADE_TICKET);
        Definition territoryClaimDefinition = read(directory.resolve("territory_claim.conf"), DEFAULT_TERRITORY_CLAIM);
        Definition guestInvitationDefinition = read(directory.resolve("guest_invitation.conf"), DEFAULT_GUEST_INVITATION);
        Definition pointRegisterDefinition = read(directory.resolve("point_register.conf"), DEFAULT_POINT_REGISTER);
        wallet = walletDefinition;
        banknote = banknoteDefinition;
        territoryClaim = territoryClaimDefinition;
        guestInvitation = guestInvitationDefinition;
        spawnEgg = spawnEggDefinition;
        invitation = invitationDefinition;
        countryManagement = countryManagementDefinition;
        tradeTicket = tradeTicketDefinition;
        pointRegister = pointRegisterDefinition;
    }

    static Definition read(Path file, Definition fallback) throws IOException {
        if (!Files.isRegularFile(file)) return fallback;
        try {
            Config config = ConfigFactory.parseFile(file.toFile()).resolve();
            String materialKey = config.getString("material");
            Material material = Material.matchMaterial(materialKey);
            if (material == null) throw new IllegalArgumentException("Unknown material: " + materialKey);
            return new Definition(material, config.getString("name"), config.getStringList("lore"));
        } catch (com.typesafe.config.ConfigException e) {
            throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    public static Definition wallet() {
        return wallet;
    }

    public static Definition banknote() {
        return banknote;
    }

    public static Definition spawnEgg() {
        return spawnEgg;
    }

    public static Definition countryInvitation() {
        return invitation;
    }

    public static Definition countryManagement() {
        return countryManagement;
    }

    public static Definition tradeTicket() {
        return tradeTicket;
    }

    public static Definition territoryClaim() {
        return territoryClaim;
    }

    public static Definition guestInvitation() {
        return guestInvitation;
    }

    public static Definition pointRegister() {
        return pointRegister;
    }

    /** Restores the defaults. Tests call this because the holder is static. */
    static void reset() {
        wallet = DEFAULT_WALLET;
        banknote = DEFAULT_BANKNOTE;
        spawnEgg = DEFAULT_SPAWN_EGG;
        invitation = DEFAULT_INVITATION;
        countryManagement = DEFAULT_COUNTRY_MANAGEMENT;
        tradeTicket = DEFAULT_TRADE_TICKET;
        territoryClaim = DEFAULT_TERRITORY_CLAIM;
        guestInvitation = DEFAULT_GUEST_INVITATION;
        pointRegister = DEFAULT_POINT_REGISTER;
    }

    private static String render(String text, Map<String, String> values) {
        String result = text;
        for (var entry : values.entrySet()) result = result.replace("%" + entry.getKey() + "%", entry.getValue());
        return result;
    }
}
