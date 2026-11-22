package com.mark1.tax.planner.importer;

import com.mark1.tax.form16.Form16PasswordException;
import com.mark1.tax.planner.PlannerController;
import com.mark1.tax.planner.PlannerController.PlannerInputException;
import com.mark1.tax.planner.market.AmfiNavService;
import com.mark1.tax.planner.market.AmfiNavService.FundNav;
import com.mark1.tax.planner.market.AmfiNavService.NavUnavailableException;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.Lot;
import com.mark1.tax.planner.portfolio.Portfolio.PriceSource;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the detailed Consolidated Account Statement that CAMS and KFintech send for mutual funds. Every purchase and
 * redemption is listed, so the units still held are rebuilt as dated lots, oldest sold first. The PDF and the
 * investor's PAN, name and contact details are never stored or returned.
 */
@Component
public class CasParser {

    public static final String SOURCE = "Your CAMS / KFintech consolidated account statement";
    private static final DateTimeFormatter DATE = new DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("dd-MMM-yyyy").toFormatter(Locale.ENGLISH);
    private static final String NUM = "\\(?-?[\\d,]+\\.\\d+\\)?";
    private static final Pattern ISIN = Pattern.compile("ISIN\\s*:\\s*(IN[A-Z0-9]{10})");
    /** "ISIN:" with the code itself wrapped onto the next line, as {@code ...(Non-Demat) - ISIN: Registrar : CAMS}. */
    private static final Pattern ISIN_LABEL = Pattern.compile("ISIN\\s*:");
    private static final Pattern LEADING_ISIN = Pattern.compile("^(IN[A-Z0-9]{10})");
    /** Mutual fund ISINs anywhere, including run into a folio number as in {@code 910117050771/0INF247L01CE3}. */
    private static final Pattern FUND_ISIN = Pattern.compile("(?<![A-Z])INF[A-Z0-9]{9}(?![A-Z0-9])");
    private static final Pattern TXN = Pattern.compile(
            "^(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+(.*?)\\s+(" + NUM + ")\\s+(" + NUM + ")\\s+(" + NUM + ")\\s+(" + NUM + ")\\s*$");
    private static final Pattern STAMP_DUTY = Pattern.compile(
            "^(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+\\*+\\s*Stamp Duty\\s*\\*+\\s+(" + NUM + ")\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern OPENING = Pattern.compile("Opening Unit Balance\\s*:\\s*(" + NUM + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLOSING = Pattern.compile("Closing Unit Balance\\s*:\\s*(" + NUM + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAV = Pattern.compile("NAV on (\\d{2}-[A-Za-z]{3}-\\d{4})\\s*:\\s*INR\\s*(" + NUM + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERIOD = Pattern.compile("(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+To\\s+(\\d{2}-[A-Za-z]{3}-\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCHEME_CODE = Pattern.compile("^[A-Z0-9]{2,12}\\s*-\\s*");
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");
    private static final LocalDate GRANDFATHERING = LocalDate.of(2018, 1, 31);
    private static final int MAX_LOTS = 500;

    private final AmfiNavService amfi;

    public CasParser(AmfiNavService amfi) {
        this.amfi = amfi;
    }

    /** {@code skipped}: schemes still held that could not be imported, with why. */
    public record CasImport(LocalDate from, LocalDate to, List<Holding> holdings, List<Skipped> skipped,
                            List<String> warnings, String source) {
    }

    public record Skipped(String name, String reason) {
    }

    private record Txn(LocalDate date, BigDecimal units, BigDecimal price) {
    }

    private static final class Scheme {
        final String name;
        final String isin;
        final List<Txn> txns = new ArrayList<>();
        BigDecimal opening = BigDecimal.ZERO;
        BigDecimal closing;
        BigDecimal nav;
        LocalDate navDate;

        Scheme(String name, String isin) {
            this.name = name;
            this.isin = isin;
        }
    }

    private static final class Open {
        final LocalDate date;
        final BigDecimal price;
        BigDecimal units;

        Open(LocalDate date, BigDecimal units, BigDecimal price) {
            this.date = date;
            this.units = units;
            this.price = price;
        }
    }

    private static final class Merged {
        final Scheme first;
        final List<Lot> lots = new ArrayList<>();
        BigDecimal units = BigDecimal.ZERO;

        Merged(Scheme first) {
            this.first = first;
        }
    }

    public CasImport parse(byte[] pdf, String password) {
        return parseText(extract(pdf, password), this::lookup);
    }

    private Optional<FundNav> lookup(String isin) {
        return amfi.byIsin(isin);
    }

    static CasImport parseText(String text, Function<String, Optional<FundNav>> isinLookup) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains("consolidated account statement") && !lower.contains("cams") && !lower.contains("kfin")) {
            throw new PlannerInputException("This doesn't look like a consolidated account statement (CAS).");
        }
        List<Scheme> schemes = schemes(text);
        if (summaryOnly(lower, schemes)) {
            long funds = FUND_ISIN.matcher(text).results().map(MatchResult::group).distinct().count();
            throw new PlannerInputException("This is the Consolidated Account Summary"
                    + (funds > 0 ? ", which lists your " + funds + " fund" + (funds == 1 ? "" : "s") : "")
                    + " but not when you bought each unit, and tax depends on that. Request it again at "
                    + "camsonline.com/Investors/Statements/Consolidated-Account-Statement with Statement type \"Detailed\" "
                    + "and a Specific Period starting before your first investment.");
        }
        if (schemes.isEmpty()) {
            if (lower.contains("nsdl") || lower.contains("cdsl")) {
                throw new PlannerInputException("This is a depository (NSDL or CDSL) statement. It lists what you hold but not "
                        + "when you bought it, which tax depends on. Upload the detailed CAS from CAMS or KFintech for your funds.");
            }
            throw new PlannerInputException("No mutual fund schemes were found in this statement.");
        }
        LocalDate from = null;
        LocalDate to = null;
        Matcher period = PERIOD.matcher(text);
        if (period.find()) {
            from = date(period.group(1));
            to = date(period.group(2));
        }

        List<Skipped> skipped = new ArrayList<>();
        Map<String, Merged> byIsin = new LinkedHashMap<>();
        for (Scheme scheme : schemes) {
            BigDecimal held = scheme.closing != null ? scheme.closing : scheme.txns.stream().map(Txn::units).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (held.compareTo(TOLERANCE) < 0) {
                continue;
            }
            if (scheme.opening.compareTo(TOLERANCE) >= 0) {
                skipped.add(new Skipped(scheme.name, "The statement starts after your first purchase, so the dates of "
                        + scheme.opening.stripTrailingZeros().toPlainString() + " units are unknown. Request a CAS from your first investment."));
                continue;
            }
            Deque<Open> open = new ArrayDeque<>();
            boolean oversold = false;
            for (Txn txn : scheme.txns) {
                if (txn.units().signum() > 0) {
                    open.addLast(new Open(txn.date(), txn.units(), txn.price()));
                    continue;
                }
                BigDecimal left = txn.units().negate();
                while (left.signum() > 0 && !open.isEmpty()) {
                    Open oldest = open.peekFirst();
                    if (oldest.units.compareTo(left) <= 0) {
                        left = left.subtract(oldest.units);
                        open.removeFirst();
                    } else {
                        oldest.units = oldest.units.subtract(left);
                        left = BigDecimal.ZERO;
                    }
                }
                oversold |= left.compareTo(TOLERANCE) > 0;
            }
            BigDecimal rebuilt = open.stream().map(o -> o.units).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (oversold || rebuilt.subtract(held).abs().compareTo(TOLERANCE) > 0) {
                skipped.add(new Skipped(scheme.name, "The statement shows " + held.stripTrailingZeros().toPlainString()
                        + " units, but its transactions add up to " + rebuilt.stripTrailingZeros().toPlainString() + ". Add this one by hand."));
                continue;
            }
            Merged merged = byIsin.computeIfAbsent(scheme.isin, isin -> new Merged(scheme));
            open.forEach(o -> merged.lots.add(new Lot(o.units, o.price, o.date, null)));
            merged.units = merged.units.add(rebuilt);
        }

        List<Holding> holdings = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        boolean amfiDown = false;
        for (Merged merged : byIsin.values()) {
            Scheme scheme = merged.first;
            if (merged.lots.size() > MAX_LOTS) {
                skipped.add(new Skipped(scheme.name, "It has more than " + MAX_LOTS + " open purchases, which is more than a holding can keep."));
                continue;
            }
            Optional<FundNav> fund = Optional.empty();
            if (!amfiDown) {
                try {
                    fund = isinLookup.apply(scheme.isin);
                } catch (NavUnavailableException exception) {
                    amfiDown = true;
                    warnings.add("Live prices from AMFI weren't reachable, so the NAV printed on your statement is used. Refresh prices later.");
                }
            }
            if (fund.isEmpty() && (scheme.nav == null || scheme.nav.signum() <= 0)) {
                skipped.add(new Skipped(scheme.name, "Its NAV couldn't be found on the statement or at AMFI."));
                continue;
            }
            HoldingKind kind = fund.map(PlannerController::guessKind).orElseGet(() -> kindFromName(scheme.name));
            Holding holding = new Holding(
                    "cas-" + scheme.isin,
                    kind,
                    fund.map(FundNav::name).orElse(scheme.name),
                    null,
                    fund.map(FundNav::code).orElse(null),
                    fund.map(FundNav::nav).orElse(scheme.nav),
                    fund.map(FundNav::date).orElse(scheme.navDate),
                    fund.isPresent() ? PriceSource.AMFI : PriceSource.STATEMENT,
                    null, null, null,
                    merged.lots.stream().sorted(Comparator.comparing(Lot::date)).toList());
            holdings.add(holding);
            if (kind.equity() && holding.lots().stream().anyMatch(lot -> !lot.date().isAfter(GRANDFATHERING))) {
                warnings.add(holding.name() + " has purchases on or before 31 Jan 2018. Add that day's NAV to them so the "
                        + "grandfathered cost is used; without it, tax on those units is overstated.");
            }
        }
        if (holdings.isEmpty() && skipped.isEmpty()) {
            throw new PlannerInputException("Every scheme on this statement has been fully redeemed, so there is nothing to import.");
        }
        return new CasImport(from, to, List.copyOf(holdings), List.copyOf(skipped), List.copyOf(warnings), SOURCE);
    }

    /**
     * The summary CAS is a table of balances (folio, ISIN, scheme, cost, units, NAV, value) with no transactions, so
     * purchase dates can't be known from it.
     */
    private static boolean summaryOnly(String lower, List<Scheme> schemes) {
        if (lower.contains("opening unit balance")) {
            return false;
        }
        return lower.contains("consolidated account summary")
                || (lower.contains("unit balance") && lower.contains("cost value"))
                || (!schemes.isEmpty() && schemes.stream().allMatch(s -> s.txns.isEmpty()));
    }

    private static List<Scheme> schemes(String text) {
        List<Scheme> schemes = new ArrayList<>();
        Scheme current = null;
        String pendingName = null;
        String previous = "";
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            Matcher isin = ISIN.matcher(line);
            Matcher leading = LEADING_ISIN.matcher(line);
            Matcher label = ISIN_LABEL.matcher(line);
            if (isin.find()) {
                current = new Scheme(schemeName(line.substring(0, isin.start()), previous), isin.group(1));
                schemes.add(current);
                pendingName = null;
            } else if (pendingName != null && leading.find()) {
                current = new Scheme(pendingName, leading.group(1));
                schemes.add(current);
                pendingName = null;
            } else if (label.find()) {
                pendingName = schemeName(line.substring(0, label.start()), previous);
                current = null;
            } else if (current != null) {
                Matcher txn = TXN.matcher(line);
                Matcher opening = OPENING.matcher(line);
                Matcher closing = CLOSING.matcher(line);
                Matcher nav = NAV.matcher(line);
                if (opening.find()) {
                    current.opening = number(opening.group(1)).abs();
                }
                if (closing.find()) {
                    current.closing = number(closing.group(1));
                }
                if (nav.find()) {
                    current.navDate = date(nav.group(1));
                    current.nav = number(nav.group(2));
                }
                Matcher stamp = STAMP_DUTY.matcher(line);
                if (txn.matches() && current.closing == null) {
                    addTxn(current, txn);
                } else if (stamp.matches() && current.closing == null) {
                    addStampDuty(current, date(stamp.group(1)), number(stamp.group(2)).abs());
                }
            }
            previous = line;
        }
        return schemes;
    }

    /** Columns are amount, units, NAV and unit balance; outflows are in brackets or negative. */
    private static void addTxn(Scheme scheme, Matcher txn) {
        LocalDate date = date(txn.group(1));
        if (date == null) {
            return;
        }
        BigDecimal amount = number(txn.group(3)).abs();
        BigDecimal units = number(txn.group(4));
        BigDecimal price = number(txn.group(5)).abs();
        if (units.signum() == 0) {
            return;
        }
        if (price.signum() == 0 && amount.signum() > 0) {
            price = amount.divide(units.abs(), 4, RoundingMode.HALF_UP);
        }
        scheme.txns.add(new Txn(date, units, price));
    }

    /** Stamp duty is part of the cost of the purchase it follows, so it lowers the taxable gain. */
    private static void addStampDuty(Scheme scheme, LocalDate date, BigDecimal duty) {
        if (scheme.txns.isEmpty() || date == null || duty.signum() == 0) {
            return;
        }
        int last = scheme.txns.size() - 1;
        Txn purchase = scheme.txns.get(last);
        if (!purchase.date().equals(date) || purchase.units().signum() <= 0) {
            return;
        }
        BigDecimal price = purchase.price().multiply(purchase.units()).add(duty).divide(purchase.units(), 6, RoundingMode.HALF_UP);
        scheme.txns.set(last, new Txn(purchase.date(), purchase.units(), price));
    }

    /** Text before "ISIN", or the line above when the name wrapped; without the registrar's scheme code. */
    private static String schemeName(String beforeIsin, String previous) {
        String name = beforeIsin.replaceAll("[-\\s]+$", "").strip();
        if (name.length() < 8 || (SCHEME_CODE.matcher(previous).find() && !SCHEME_CODE.matcher(name).find())) {
            name = (previous + " " + name).strip();
        }
        name = SCHEME_CODE.matcher(name).replaceFirst("");
        name = name.replaceAll("(?i)\\(\\s*(Advisor|formerly|erstwhile|Non[- ]?Demat|Demat)[^)]*\\)?", "")
                .replaceAll("Registrar\\s*:.*$", "")
                .replaceAll("\\s{2,}", " ")
                .replaceAll("[-\\s]+$", "")
                .strip();
        return name.length() > 160 ? name.substring(0, 160) : name;
    }

    static HoldingKind kindFromName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("gold") || n.contains("silver") || n.contains("international") || n.contains("global")
                || n.contains("nasdaq") || n.contains("fund of fund") || n.contains("fof") || n.contains("multi asset")
                || n.contains("balanced advantage") || n.contains("dynamic asset") || n.contains("conservative hybrid")) {
            return HoldingKind.OTHER_FUND;
        }
        if (n.contains("liquid") || n.contains("debt") || n.contains("bond") || n.contains("gilt") || n.contains("duration")
                || n.contains("money market") || n.contains("overnight") || n.contains("corporate") || n.contains("banking & psu")
                || n.contains("banking and psu") || n.contains("credit risk") || n.contains("floater") || n.contains("income")
                || n.contains("treasury") || n.contains("savings fund") || n.contains("fixed maturity")) {
            return HoldingKind.DEBT_FUND;
        }
        return HoldingKind.EQUITY_FUND;
    }

    private static BigDecimal number(String raw) {
        String s = raw.replace(",", "").strip();
        boolean negative = s.startsWith("(") || s.startsWith("-");
        s = s.replace("(", "").replace(")", "").replace("-", "");
        BigDecimal value = new BigDecimal(s);
        return negative ? value.negate() : value;
    }

    private static LocalDate date(String raw) {
        try {
            return LocalDate.parse(raw, DATE);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static String extract(byte[] pdf, String password) {
        if (pdf == null || pdf.length == 0) {
            throw new PlannerInputException("Choose your CAS PDF.");
        }
        try (PDDocument document = Loader.loadPDF(pdf, password == null ? "" : password)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        } catch (InvalidPasswordException exception) {
            throw new Form16PasswordException(password);
        } catch (IOException exception) {
            throw new PlannerInputException("The PDF could not be read.");
        }
    }
}
