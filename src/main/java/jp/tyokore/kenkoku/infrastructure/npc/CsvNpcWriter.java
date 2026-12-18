package jp.tyokore.kenkoku.infrastructure.npc;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

/** Renders one NPC definition as CSV that {@link CsvNpcReader} reads back unchanged. */
public final class CsvNpcWriter {
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder()
            .setHeader(CsvNpcReader.HEADER.toArray(String[]::new)).get();

    public String write(NpcFileDefinition npc) {
        var out = new StringWriter();
        try (var printer = FORMAT.print(out)) {
            row(printer, "npc", npc.id(), null, npc.name(), npc.type().name(), null,
                    npc.skin(), npc.level(), npc.profession(), null, null);
            for (Offer offer : npc.offers()) {
                if (offer.definition() == null) {
                    row(printer, "reference", offer.tradeId(), offer.slot(), null, null, offer.viewItemId(),
                            null, null, null, null, null);
                    continue;
                }
                TradeFileDefinition trade = offer.definition();
                row(printer, "trade", offer.tradeId(), offer.slot(), trade.title(), trade.type().name(),
                        offer.viewItemId(), null, null, null, trade.limit(), null);
                if (trade.costs().currencyCost() != 0) {
                    row(printer, "cost", null, offer.slot(), null, null, null, null, null, null, null,
                            trade.costs().currencyCost());
                }
                for (ItemAmount item : trade.costs().items()) {
                    row(printer, "cost", item.key(), offer.slot(), null, null, null, null, null, null, null, item.amount());
                }
                if (trade.currencyReward() != 0) {
                    row(printer, "reward", null, offer.slot(), null, null, null, null, null, null, null,
                            trade.currencyReward());
                }
                for (ItemAmount item : trade.itemRewards()) {
                    row(printer, "reward", item.key(), offer.slot(), null, null, null, null, null, null, null, item.amount());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    private static void row(CSVPrinter printer, Object... values) throws IOException {
        printer.printRecord(values);
    }
}
