package com.mark1.tax.form16;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxProfile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.mark1.tax.form16.Form16Parser.TOLERANCE;
import static com.mark1.tax.form16.Form16Parser.check;
import static com.mark1.tax.form16.Form16Parser.checkChapter;
import static com.mark1.tax.form16.Form16Parser.diff;
import static com.mark1.tax.form16.Form16Parser.financialYear;
import static com.mark1.tax.form16.Form16Parser.group;
import static com.mark1.tax.form16.Form16Parser.nz;
import static com.mark1.tax.form16.Form16Parser.sum;
import static com.mark1.tax.form16.Form16Parser.value;

/**
 * Form 16 Part B issued by the Air Force Central Accounts Office (AFCAO). Amounts are whole rupees
 * left-padded with asterisks ({@code **42087}, {@code ******0}) and Chapter VI-A rows use their own lettering.
 */
final class AfcaoForm16Reader {

    private static final Pattern TRAILING_AMOUNTS = Pattern.compile("((?:\\s+-?\\**-?\\d+)+)\\s*$");
    private static final Pattern AMOUNT = Pattern.compile("(-?)\\**(-?)(\\d+)");
    private static final Pattern QUARTER = Pattern.compile("^\\s*([1-4])\\s+[A-Z0-9]{6,10}\\s+(\\**\\d+)\\s+(\\**\\d+)\\s*$");
    private static final List<String> RANKS = List.of(
            "AIR CHIEF MARSHAL", "AIR MARSHAL", "AIR VICE MARSHAL", "AIR CMDE", "GP CAPT", "WG CDR", "SQN LDR",
            "FLT LT", "FG OFFR", "AGNIVEER VAYU", "AGNIVEER", "MWO", "JWO", "WO", "SGT", "CPL", "LAC", "AC");

    private AfcaoForm16Reader() {
    }

    static boolean matches(String text) {
        return text.contains("AFCAO") || text.contains("INDIAN AIR FORCE")
                || (text.contains("Opted for Old Tax Regime") && text.contains("Total Salary Received from current Employer"));
    }

    static ExtractedForm16 read(String text) {
        List<String> lines = text.lines().toList();
        int chapterStart = indexOf(lines, "Deductions under Chapter VIA", 0);
        int chapterEnd = indexOf(lines, "Aggregate admissible deductions", Math.max(chapterStart, 0));
        int noteStart = indexOf(lines, "Nature of Salary", 0);
        List<String> head = lines.subList(0, chapterStart < 0 ? lines.size() : chapterStart);
        List<String> note = noteStart < 0 ? List.of() : lines.subList(noteStart, lines.size());

        Boolean optedOld = yesNo(text, "Opted for Old Tax Regime\\s*(YES|NO)");
        boolean newRegime = optedOld == null || !optedOld;
        String fyStart = group(text, "FY:\\s*(\\d{4})-\\d{2}");
        Field<String> assessmentYear = Field.high(group(text, "AY:\\s*(\\d{4}-\\d{2})"));
        String financialYear = fyStart != null
                ? "fy" + fyStart + "-" + String.format("%02d", (Integer.parseInt(fyStart) + 1) % 100)
                : financialYear(assessmentYear.value());

        Map<String, Field<BigDecimal>> f = new LinkedHashMap<>();
        f.put("salary", first(head, "^\\s*\\(a\\)\\s*Salary\\b"));
        f.put("otherEmployer", first(head, "Salary received from other Employer"));
        f.put("exempt10_7", first(head, "exempt u/s 10\\(7\\)"));
        f.put("hra", first(head, "House rent allowance u/s 10\\(13A\\)"));
        f.put("exempt10_14i", first(head, "exempt u/s 10\\(14\\(i\\)\\)"));
        f.put("exempt10_14ii", first(head, "exempt u/s 10\\(14\\(ii\\)\\)"));
        f.put("exempt10_26", first(head, "exempt u/s 10\\(26\\)"));
        f.put("exemptTotal", first(head, "Total exemption claimed u/s 10"));
        f.put("currentEmployerSalary", first(head, "Total Salary Received from current Employer"));
        f.put("standardDeduction", first(head, "Standard deduction under section\\s*16\\(ia\\)"));
        f.put("professionalTax", first(head, "Tax on employment under section\\s*16\\(iii\\)"));
        f.put("section16Total", first(head, "Total deductions u/s 16"));
        f.put("incomeFromSalary", first(head, "Income chargeable under head salaries"));
        f.put("houseProperty", first(head, "Income/Loss from House Property"));
        f.put("otherSourcesOnly", first(head, "Income under head Other Sources"));
        f.put("pfInterest", first(head, "Interest on PF Contribution"));
        f.put("otherIncomeTotal", first(head, "Total amount of other income reported"));
        f.put("grossTotalIncome", first(head, "Gross Total Income"));
        f.put("chapterViaTotal", aggregate(lines, chapterEnd));
        f.put("taxable", first(lines, "^\\s*12\\.\\s*Total Income"));
        f.put("tax", first(lines, "^\\s*13\\.\\s*Tax on Total Income"));
        f.put("rebate", first(lines, "Rebate u/s 87A"));
        f.put("surcharge", first(lines, "^\\s*16\\.\\s*Surcharge"));
        f.put("cess", first(lines, "Health and Education Cess"));
        f.put("taxPayable", first(lines, "^\\s*18\\.\\s*Total tax payable"));
        f.put("relief89", first(lines, "Relief under Sec(tion)? 89"));
        f.put("netTaxPayable", first(lines, "^\\s*20\\.\\s*Net tax payable"));
        f.put("tds192", first(lines, "Tax deducted at source under Sec 192\\(1\\)"));
        f.put("basic", first(note, "Basic Salary"));
        f.put("da", first(note, "Dearness Allowance"));
        f.put("hraReceived", first(note, "House Rent Allowance"));
        f.put("noteTotal", first(note, "^\\s*TOTAL\\b"));
        BigDecimal otherSources = sum(f, "otherSourcesOnly", "pfInterest");
        f.put("otherSources", Field.high(otherSources));

        ChapterRows chapter = chapterRows(chapterStart < 0 ? List.of() : lines.subList(chapterStart, chapterEnd < 0 ? lines.size() : chapterEnd));
        List<TdsQuarter> quarters = quarters(head);
        BigDecimal quarterTds = quarters.stream().map(TdsQuarter::taxDeducted).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ConsistencyCheck> checks = new ArrayList<>();
        Set<String> suspect = new HashSet<>();
        Set<String> verified = new HashSet<>();
        check(checks, suspect, verified, f, "Salary from this employer = 1(a) + 1(b) - section 10 exemptions",
                "currentEmployerSalary", diffOf(sum(f, "salary", "otherEmployer"), value(f, "exemptTotal")),
                "salary", "otherEmployer", "exemptTotal");
        check(checks, suspect, verified, f, "Section 16 total = 4(a) + 4(b)",
                "section16Total", sum(f, "standardDeduction", "professionalTax"), "standardDeduction", "professionalTax");
        check(checks, suspect, verified, f, "Salary income = salary received - section 16",
                "incomeFromSalary", diff(f, "currentEmployerSalary", "section16Total"), "currentEmployerSalary", "section16Total");
        check(checks, suspect, verified, f, "Other income total = house property + other sources + PF interest",
                "otherIncomeTotal", sum(f, "houseProperty", "otherSourcesOnly", "pfInterest"),
                "houseProperty", "otherSourcesOnly", "pfInterest");
        check(checks, suspect, verified, f, "Gross total income = salary income + other income",
                "grossTotalIncome", sum(f, "incomeFromSalary", "otherIncomeTotal"), "incomeFromSalary", "otherIncomeTotal");
        checkChapter(checks, suspect, verified, f, chapter.deductible);
        BigDecimal chapterTotal = value(f, "chapterViaTotal") != null ? value(f, "chapterViaTotal") : chapter.deductible.total();
        check(checks, suspect, verified, f, "Taxable income = gross total income - Chapter VI-A",
                "taxable", diffOf(value(f, "grossTotalIncome"), chapterTotal), "grossTotalIncome");
        BigDecimal payable = value(f, "tax") == null ? null
                : value(f, "tax").add(nz(value(f, "surcharge"))).add(nz(value(f, "cess"))).subtract(nz(value(f, "rebate")));
        check(checks, suspect, verified, f, "Tax payable = tax + surcharge + cess - rebate",
                "taxPayable", payable, "tax", "surcharge", "cess", "rebate");
        check(checks, suspect, verified, f, "Net tax payable = tax payable - relief under section 89",
                "netTaxPayable", diff(f, "taxPayable", "relief89"), "taxPayable", "relief89");
        check(checks, suspect, verified, f, "Salary breakdown in Note 1 adds up to salary 1(a)",
                "salary", value(f, "noteTotal"), "noteTotal");
        if (value(f, "tds192") != null && !quarters.isEmpty()) {
            boolean ok = value(f, "tds192").subtract(quarterTds).abs().compareTo(TOLERANCE) <= 0;
            checks.add(new ConsistencyCheck("Quarterly TDS = tax deducted under section 192(1)", ok, value(f, "tds192"), quarterTds));
        }

        suspect.forEach(name -> f.computeIfPresent(name, (key, field) -> field.suspect()));
        verified.stream().filter(name -> !suspect.contains(name))
                .forEach(name -> f.computeIfPresent(name, (key, field) -> field.verified()));

        String employeePan = group(text, "\\bPAN\\s+([A-Z]{5}\\d{4}[A-Z])\\b");
        AgeGroup ageGroup = ageGroup(group(text, "\\bDOB\\s+(\\d{2}-[A-Za-z]{3}-\\d{2,4})"), financialYear);
        BigDecimal tds = quarters.isEmpty() ? value(f, "tds192") : quarterTds;
        BigDecimal basicPlusDa = sum(f, "basic", "da");

        List<String> warnings = new ArrayList<>();
        if (optedOld == null) {
            warnings.add("The regime question was not found. The new regime is assumed because it is the default.");
        }
        BigDecimal listedExemptions = nz(sum(f, "exempt10_7", "hra", "exempt10_14i", "exempt10_14ii", "exempt10_26"));
        if (value(f, "exemptTotal") != null && listedExemptions.subtract(value(f, "exemptTotal")).compareTo(TOLERANCE) > 0) {
            warnings.add("Section 10 allowances of " + rupees(listedExemptions.subtract(value(f, "exemptTotal")))
                    + " are listed but not included in the exemption total, so they were not deducted from salary"
                    + (newRegime ? ". Under the new regime most of these allowances are not exempt." : "."));
        }
        if (chapter.groupGross().compareTo(chapter.groupDeductible()) > 0 && newRegime) {
            warnings.add("Section 80C payments of " + rupees(chapter.groupGross()) + " are shown but not deducted because this Form 16 uses the new regime."
                    + " They are kept in your profile so the old-regime comparison can use them (capped at the Section 80C limit).");
        }
        if (value(f, "pfInterest") != null && value(f, "pfInterest").signum() > 0) {
            warnings.add("Interest of " + rupees(value(f, "pfInterest")) + " on provident fund contributions above the yearly limit is taxable and is included in other income.");
        }
        if (value(f, "relief89") != null && value(f, "relief89").signum() > 0) {
            warnings.add("Relief under section 89 of " + rupees(value(f, "relief89")) + " lowers the tax on this Form 16. The comparison uses tax before that relief.");
        }
        if (value(f, "otherEmployer") != null && value(f, "otherEmployer").signum() > 0) {
            warnings.add("Salary from another employer is included. TDS from that employer is not on this Form 16, so the balance due is incomplete until you add it.");
        }
        if (value(f, "basic") == null) {
            warnings.add("Basic pay was not in Note 1, so employer NPS and HRA what-if amounts need that figure from you.");
        }
        checks.stream().filter(check -> !check.passed()).forEach(check ->
                warnings.add("Check failed: " + check.name() + ". Printed " + check.printed() + ", computed " + check.computed() + ". Please review those values."));
        if (value(f, "salary") == null || value(f, "taxable") == null) {
            warnings.add("Key salary figures were not found. This layout may be unsupported, so please enter the values manually.");
        }

        TaxProfile suggested = new TaxProfile(
                financialYear,
                ageGroup == null ? AgeGroup.BELOW_60 : ageGroup,
                true,
                null,
                newRegime ? Regime.NEW : Regime.OLD,
                new Income(
                        value(f, "salary"),
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        value(f, "otherEmployer"),
                        basicPlusDa,
                        value(f, "hraReceived"),
                        BigDecimal.ZERO,
                        value(f, "hra"),
                        BigDecimal.ZERO,
                        diffOf(value(f, "exemptTotal"), value(f, "hra")).max(BigDecimal.ZERO),
                        value(f, "professionalTax"),
                        value(f, "houseProperty"),
                        false,
                        otherSources
                ),
                new Deductions(
                        chapter.gross("a"),
                        chapter.gross("b"),
                        chapter.gross("c"),
                        chapter.deductible.value("e"),
                        chapter.deductible.value("f"),
                        chapter.deductible.agniveer(),
                        chapter.deductible.value("g"),
                        chapter.deductible.value("h"),
                        chapter.deductible.value("k"),
                        chapter.deductible.value("l"),
                        BigDecimal.ZERO,
                        chapter.deductible.other(),
                        ageGroup != null && ageGroup != AgeGroup.BELOW_60,
                        false,
                        false
                ),
                tds,
                value(f, "taxPayable"),
                true,
                null,
                null
        );

        return new ExtractedForm16(
                Field.high(lines.stream().map(String::trim).filter(line -> !line.isEmpty()).findFirst().orElse(null)),
                Field.high(group(text, "TAN\\s*:\\s*([A-Z]{4}\\d{5}[A-Z])")),
                Field.high(null),
                employeeName(lines),
                Field.high(employeePan),
                Form16Parser.mask(employeePan),
                assessmentYear,
                Field.high(financialYear),
                Field.high(null),
                Field.high(null),
                Field.high(group(text, "Form16 No:\\s*(\\d+)")),
                optedOld == null ? Field.medium(newRegime) : Field.high(newRegime),
                f.get("salary"),
                Field.high(null),
                Field.high(null),
                f.get("otherEmployer"),
                f.get("hra"),
                Field.high(null),
                f.get("standardDeduction"),
                f.get("professionalTax"),
                f.get("incomeFromSalary"),
                f.get("houseProperty"),
                f.get("otherSources"),
                f.get("grossTotalIncome"),
                chapter.deductible.field("a"),
                chapter.deductible.field("b"),
                chapter.deductible.field("c"),
                chapter.deductible.field("e"),
                chapter.deductible.field("f"),
                chapter.deductible.field("g"),
                chapter.deductible.field("h"),
                chapter.deductible.field("k"),
                chapter.deductible.field("l"),
                f.get("taxable"),
                f.get("tax"),
                f.get("rebate"),
                f.get("surcharge"),
                f.get("cess"),
                f.get("taxPayable"),
                Field.high(tds),
                f.get("basic"),
                f.get("hraReceived"),
                Field.high(null),
                Field.high(chapter.deductible.other()),
                quarters,
                List.copyOf(checks),
                List.copyOf(warnings),
                suggested,
                ExtractedForm16.LAYOUT_AFCAO,
                null,
                null,
                null,
                null
        );
    }

    /** Rows keyed by the TRACES letters used elsewhere (a=80C, b=80CCC, c=80CCD(1), e=80CCD(1B), f=80CCD(2), g=80D, h=80E, k=80G, l=80TTA, n=other). */
    private static ChapterRows chapterRows(List<String> lines) {
        ChapterRows rows = new ChapterRows();
        BigDecimal groupDeductible = null;
        BigDecimal other = null;
        for (String line : lines) {
            List<BigDecimal> amounts = amounts(line);
            if (amounts.isEmpty()) {
                continue;
            }
            String key = chapterKey(line);
            if (key == null) {
                if (line.matches("(?i).*Total Deduction\\s*\\(10a.*")) {
                    groupDeductible = amounts.get(amounts.size() - 1);
                }
                continue;
            }
            BigDecimal last = amounts.get(amounts.size() - 1);
            switch (key) {
                case "a", "b", "c" -> {
                    rows.gross.put(key, amounts.get(0));
                    if (amounts.size() >= 3) {
                        rows.deductible.put(key, last);
                    }
                }
                case "n" -> other = nz(other).add(last);
                default -> rows.deductible.put(key, last);
            }
        }
        if (groupDeductible != null) {
            BigDecimal left = groupDeductible;
            for (String key : List.of("a", "b", "c")) {
                BigDecimal gross = rows.gross.get(key);
                if (gross != null && rows.deductible.value(key) == null) {
                    BigDecimal share = gross.min(left).max(BigDecimal.ZERO);
                    rows.deductible.put(key, share);
                    left = left.subtract(share);
                }
            }
        }
        if (other != null) {
            rows.deductible.put("n", other);
        }
        return rows;
    }

    private static String chapterKey(String line) {
        String upper = line.toUpperCase(Locale.ROOT);
        if (upper.matches(".*SECTION\\s*80CCD\\s*\\(1B\\).*")) {
            return "e";
        }
        if (upper.matches(".*SECTION\\s*80CCD\\s*\\(2\\).*")) {
            return "f";
        }
        if (upper.matches(".*SECTION\\s*80CCD\\s*\\(1\\).*")) {
            return "c";
        }
        if (upper.matches(".*SECTION\\s*80CCC\\b.*")) {
            return "b";
        }
        if (upper.matches(".*SECTION\\s*80C(?![A-Z]).*")) {
            return "a";
        }
        if (upper.matches(".*SECTION\\s*80D(?![A-Z]).*")) {
            return "g";
        }
        if (upper.matches(".*SECTION\\s*80E(?![A-Z]).*")) {
            return "h";
        }
        if (upper.matches(".*SECTION\\s*80G(?![A-Z]).*")) {
            return "k";
        }
        if (upper.matches(".*SECTION\\s*80TTA\\b.*")) {
            return "l";
        }
        if (upper.matches(".*SECTION\\s*80[A-Z]+.*") && !upper.contains("TOTAL")) {
            return "n";
        }
        return null;
    }

    private static List<TdsQuarter> quarters(List<String> lines) {
        List<TdsQuarter> quarters = new ArrayList<>();
        for (String line : lines) {
            Matcher matcher = QUARTER.matcher(line);
            if (matcher.find()) {
                quarters.add(new TdsQuarter("Q" + matcher.group(1), null,
                        parse(matcher.group(2)), parse(matcher.group(3))));
            }
        }
        return List.copyOf(quarters);
    }

    private static Field<String> employeeName(List<String> lines) {
        int header = indexOf(lines, "SERVICE NO", 0);
        if (header < 0 || header + 1 >= lines.size() || !lines.get(header).toUpperCase(Locale.ROOT).contains("NAME")) {
            return Field.high(null);
        }
        String[] tokens = lines.get(header + 1).trim().split("\\s+");
        if (tokens.length < 4) {
            return Field.high(null);
        }
        boolean hasCategory = lines.get(header).toUpperCase(Locale.ROOT).matches(".*\\bCS\\b.*");
        String rest = String.join(" ", List.of(tokens).subList(hasCategory ? 2 : 1, tokens.length - 1));
        for (String rank : RANKS) {
            if (rest.toUpperCase(Locale.ROOT).startsWith(rank + " ")) {
                return Field.medium(rest.substring(rank.length()).trim());
            }
        }
        return Field.low(rest);
    }

    /** Age group for the year: a person is a senior citizen if they turn 60 at any time during it. */
    private static AgeGroup ageGroup(String dob, String financialYear) {
        if (dob == null || financialYear == null) {
            return null;
        }
        LocalDate yearEnd = LocalDate.of(Integer.parseInt(financialYear.substring(2, 6)) + 1, 3, 31);
        DateTimeFormatter format = new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern("dd-MMM-")
                .appendValueReduced(ChronoField.YEAR, 2, 4, yearEnd.getYear() - 99)
                .toFormatter(Locale.ENGLISH);
        LocalDate born;
        try {
            born = LocalDate.parse(dob, format);
        } catch (DateTimeParseException exception) {
            return null;
        }
        int age = Period.between(born, yearEnd).getYears();
        if (age >= 80) {
            return AgeGroup.SUPER_SENIOR;
        }
        return age >= 60 ? AgeGroup.SENIOR : AgeGroup.BELOW_60;
    }

    private static Field<BigDecimal> aggregate(List<String> lines, int at) {
        if (at < 0) {
            return Field.high(null);
        }
        List<BigDecimal> amounts = amounts(lines.get(at));
        if (amounts.isEmpty() && at + 1 < lines.size()) {
            amounts = amounts(lines.get(at + 1));
        }
        return Field.high(amounts.isEmpty() ? null : amounts.get(amounts.size() - 1));
    }

    /** The amount at the end of the first line matching {@code label}; labels such as "Sec 89" can end in digits too. */
    private static Field<BigDecimal> first(List<String> lines, String label) {
        Pattern pattern = Pattern.compile(label, Pattern.CASE_INSENSITIVE);
        for (String line : lines) {
            if (pattern.matcher(line).find()) {
                List<BigDecimal> amounts = amounts(line);
                return Field.high(amounts.isEmpty() ? null : amounts.get(amounts.size() - 1));
            }
        }
        return Field.high(null);
    }

    static List<BigDecimal> amounts(String line) {
        Matcher trailing = TRAILING_AMOUNTS.matcher(line);
        if (!trailing.find()) {
            return List.of();
        }
        List<BigDecimal> amounts = new ArrayList<>();
        Matcher amount = AMOUNT.matcher(trailing.group(1));
        while (amount.find()) {
            BigDecimal value = new BigDecimal(amount.group(3));
            amounts.add(amount.group(1).isEmpty() && amount.group(2).isEmpty() ? value : value.negate());
        }
        return amounts;
    }

    private static BigDecimal parse(String raw) {
        return amounts(" " + raw).get(0);
    }

    private static int indexOf(List<String> lines, String marker, int from) {
        String lower = marker.toLowerCase(Locale.ROOT);
        for (int i = Math.max(0, from); i < lines.size(); i++) {
            if (lines.get(i).toLowerCase(Locale.ROOT).contains(lower)) {
                return i;
            }
        }
        return -1;
    }

    private static Boolean yesNo(String text, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text);
        return matcher.find() ? matcher.group(1).equalsIgnoreCase("YES") : null;
    }

    private static BigDecimal diffOf(BigDecimal left, BigDecimal right) {
        return left == null ? null : left.subtract(nz(right));
    }

    private static String rupees(BigDecimal amount) {
        return com.mark1.tax.engine.Money.format(amount);
    }

    private static final class ChapterRows {
        private final Form16Parser.ChapterSix deductible = new Form16Parser.ChapterSix();
        private final Map<String, BigDecimal> gross = new LinkedHashMap<>();

        /** The gross amount for 80C, 80CCC and 80CCD(1), falling back to the deductible amount. */
        BigDecimal gross(String key) {
            return gross.getOrDefault(key, deductible.value(key));
        }

        BigDecimal groupGross() {
            return nz(gross("a")).add(nz(gross("b"))).add(nz(gross("c")));
        }

        BigDecimal groupDeductible() {
            return nz(deductible.value("a")).add(nz(deductible.value("b"))).add(nz(deductible.value("c")));
        }
    }
}
