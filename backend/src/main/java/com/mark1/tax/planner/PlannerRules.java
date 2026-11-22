package com.mark1.tax.planner;

import com.mark1.tax.planner.portfolio.HoldingKind;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Capital-gains rates, charges, loan norms and return assumptions from {@code planner-rules.yaml}. */
@Component
public class PlannerRules {

    private final LocalDate reviewedOn;
    private final CapitalGains capitalGains;
    private final Charges charges;
    private final Loans loans;
    private final String assetSource;
    private final List<AssetClass> assets;
    private final Map<HoldingKind, String> holdingGrowth;

    public PlannerRules() {
        Map<String, Object> root;
        try (InputStream in = new ClassPathResource("planner-rules.yaml").getInputStream()) {
            root = new Yaml().load(in);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read planner rules.", exception);
        }
        reviewedOn = date(root.get("reviewedOn"));
        Map<String, Object> cg = map(root, "capitalGains");
        capitalGains = new CapitalGains(text(cg, "source"), date(cg.get("effectiveFrom")),
                decimal(cg.get("equityShortTermPercent")), decimal(cg.get("longTermPercent")),
                decimal(cg.get("equityLongTermExemption")), integer(cg.get("listedLongTermAfterMonths")),
                integer(cg.get("unlistedLongTermAfterMonths")), date(cg.get("debtFundSlabFrom")),
                date(cg.get("grandfatherDate")), decimal(cg.get("cessPercent")));
        Map<String, Object> ch = map(root, "charges");
        charges = new Charges(text(ch, "source"), date(ch.get("effectiveFrom")),
                decimal(ch.get("sttDeliverySellPercent")), decimal(ch.get("sttEquityFundSellPercent")),
                decimal(ch.get("exchangeTransactionPercent")), decimal(ch.get("sebiFeePercent")),
                decimal(ch.get("gstPercent")), decimal(ch.get("brokeragePerOrder")), decimal(ch.get("dpChargePerScrip")));
        Map<String, Object> ln = map(root, "loans");
        Map<String, Object> personal = map(ln, "personal");
        Map<String, Object> funds = map(ln, "againstFunds");
        Map<String, Object> shares = map(ln, "againstShares");
        loans = new Loans(text(ln, "source"),
                new LoanNorm(decimal(personal.get("ratePercent")), decimal(personal.get("processingFeePercent")), null, null),
                new LoanNorm(decimal(funds.get("ratePercent")), decimal(funds.get("processingFeePercent")),
                        decimal(funds.get("equityLtvPercent")), decimal(funds.get("debtLtvPercent"))),
                new LoanNorm(decimal(shares.get("ratePercent")), decimal(shares.get("processingFeePercent")),
                        decimal(shares.get("ltvPercent")), decimal(shares.get("ltvPercent"))));
        Map<String, Object> as = map(root, "assets");
        assetSource = text(as, "source");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> classes = (List<Map<String, Object>>) as.get("classes");
        assets = classes.stream().map(PlannerRules::asset).toList();
        Map<HoldingKind, String> growth = new EnumMap<>(HoldingKind.class);
        map(root, "holdingGrowth").forEach((kind, asset) -> growth.put(HoldingKind.valueOf(kind), asset.toString()));
        holdingGrowth = Map.copyOf(growth);
    }

    public LocalDate reviewedOn() {
        return reviewedOn;
    }

    public CapitalGains capitalGains() {
        return capitalGains;
    }

    public Charges charges() {
        return charges;
    }

    public Loans loans() {
        return loans;
    }

    public String assetSource() {
        return assetSource;
    }

    public List<AssetClass> assets() {
        return assets;
    }

    public AssetClass asset(String id) {
        return assets.stream().filter(asset -> asset.id().equals(id)).findFirst()
                .orElseThrow(() -> new NoSuchElementException("Unknown asset class " + id));
    }

    /** The asset class whose return assumptions a holding of this kind follows. */
    public AssetClass growthOf(HoldingKind kind) {
        return asset(holdingGrowth.get(kind));
    }

    public record CapitalGains(String source, LocalDate effectiveFrom, BigDecimal equityShortTermPercent,
                               BigDecimal longTermPercent, BigDecimal equityLongTermExemption,
                               int listedLongTermAfterMonths, int unlistedLongTermAfterMonths,
                               LocalDate debtFundSlabFrom, LocalDate grandfatherDate, BigDecimal cessPercent) {
    }

    public record Charges(String source, LocalDate effectiveFrom, BigDecimal sttDeliverySellPercent,
                          BigDecimal sttEquityFundSellPercent, BigDecimal exchangeTransactionPercent,
                          BigDecimal sebiFeePercent, BigDecimal gstPercent, BigDecimal brokeragePerOrder,
                          BigDecimal dpChargePerScrip) {
    }

    /** LTV percents are null for unsecured loans; for shares both are the same. */
    public record LoanNorm(BigDecimal ratePercent, BigDecimal processingFeePercent, BigDecimal equityLtvPercent,
                           BigDecimal debtLtvPercent) {
    }

    public record Loans(String source, LoanNorm personal, LoanNorm againstFunds, LoanNorm againstShares) {
    }

    /** {@code returns} are yearly percents for the conservative, moderate and optimistic scenarios. */
    public record AssetClass(String id, String name, List<BigDecimal> returns, String risk, String liquidity,
                             String tax, String costs, String drawdown) {

        public BigDecimal returnFor(Scenario scenario) {
            return returns.get(scenario.ordinal());
        }
    }

    public enum Scenario { CONSERVATIVE, MODERATE, OPTIMISTIC }

    @SuppressWarnings("unchecked")
    private static AssetClass asset(Map<String, Object> values) {
        List<Object> returns = (List<Object>) values.get("returns");
        return new AssetClass(text(values, "id"), text(values, "name"), returns.stream().map(PlannerRules::decimal).toList(),
                text(values, "risk"), text(values, "liquidity"), text(values, "tax"), text(values, "costs"),
                text(values, "drawdown"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> root, String key) {
        return (Map<String, Object>) root.get(key);
    }

    private static String text(Map<String, Object> root, String key) {
        return root.get(key).toString();
    }

    private static int integer(Object value) {
        return Integer.parseInt(value.toString());
    }

    private static BigDecimal decimal(Object value) {
        return new BigDecimal(value.toString());
    }

    private static LocalDate date(Object value) {
        return value instanceof java.util.Date d
                ? d.toInstant().atZone(java.time.ZoneOffset.UTC).toLocalDate()
                : LocalDate.parse(value.toString());
    }
}
