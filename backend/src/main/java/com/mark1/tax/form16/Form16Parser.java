package com.mark1.tax.form16;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Deductions;
import com.mark1.tax.engine.Income;
import com.mark1.tax.engine.Regime;
import com.mark1.tax.engine.TaxProfile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class Form16Parser {

    private static final Pattern MONEY = Pattern.compile("(\\d{1,3}(?:,\\d{2,3})+|\\d+)\\.\\d{2}");
    private static final Pattern QUARTER = Pattern.compile(
            "Q([1-4])\\s+\\S+\\s+([\\d,]+\\.\\d{2})\\s+([\\d,]+\\.\\d{2})\\s+([\\d,]+\\.\\d{2})");
    static final BigDecimal TOLERANCE = BigDecimal.ONE;

    public ExtractedForm16 parse(byte[] pdf, String password) {
        return parseText(extract(pdf, password));
    }

    public String readText(byte[] pdf, String password) {
        return extract(pdf, password);
    }

    /** Returns the PDF with its password protection removed. */
    public byte[] unlock(byte[] pdf, String password) {
        try (PDDocument document = Loader.loadPDF(pdf, password == null ? "" : password)) {
            document.setAllSecurityToBeRemoved(true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (InvalidPasswordException exception) {
            throw new Form16PasswordException(password);
        } catch (IOException exception) {
            throw new Form16ParseException("The PDF could not be read.");
        }
    }

    public ExtractedForm16 parseText(String text) {
        if (text == null || text.isBlank()) {
            throw new Form16ParseException("No text could be read from this PDF. If it is a scan, enter the values manually.");
        }
        if (text.contains("Form 130") || text.contains("FORM NO. 130")) {
            throw new Form16ParseException("Form 130 is not supported yet.");
        }
        if (AfcaoForm16Reader.matches(text)) {
            return AfcaoForm16Reader.read(text);
        }
        int partBAt = text.indexOf("PART B");
        if (partBAt < 0) {
            throw new Form16ParseException("This PDF does not look like a Form 16 with Part B.");
        }
        String partA = text.substring(0, partBAt);
        int form12At = indexOfEither(text, "FORM No.12BA", "FORM No. 12BA");
        String partB = text.substring(partBAt, form12At > partBAt ? form12At : text.length());
        String form12 = form12At > partBAt ? text.substring(form12At) : "";
        int annexureAt = text.indexOf("Annexure to Form No. 16");
        String annexure = annexureAt >= 0 ? text.substring(annexureAt) : "";

        Field<String> employeeName = Field.high(group(text, "Employee Name\\s+([A-Za-z]+(?: [A-Za-z]+)*)"));
        Field<String> employeePan = Field.high(group(text, "Employee PAN / Aadhaar\\s+([A-Z]{5}\\d{4}[A-Z])"));
        Field<String> assessmentYear = Field.high(group(text, "Assessment Year\\s+(\\d{4}-\\d{2})"));
        String financialYear = financialYear(assessmentYear.value());
        Field<String> periodFrom = Field.high(group(partA, "(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+\\d{2}-[A-Za-z]{3}-\\d{4}"));
        Field<String> periodTo = Field.high(secondGroup(partA, "(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+(\\d{2}-[A-Za-z]{3}-\\d{4})"));
        Boolean optedOut = yesNo(partB, "115BAC\\(1A\\)\\?\\s*(Yes|No)");
        boolean newRegime = optedOut == null || !optedOut;

        Map<String, Field<BigDecimal>> f = new LinkedHashMap<>();
        f.put("salary", amount(partB, "section 17\\(1\\)", 80));
        f.put("perquisites", amount(partB, "section 17\\(2\\)", 160));
        f.put("profits", amount(partB, "section 17\\(3\\)", 160));
        f.put("grossTotal1d", amount(partB, "\\(d\\)\\s+Total\\s", 20));
        f.put("otherEmployer", amount(partB, "other employer\\(s\\)", 40));
        f.put("lta", amount(partB, "section 10\\(5\\)", 40));
        f.put("hra", amount(partB, "section 10\\(13A\\)", 40));
        f.put("exemptTotal", amount(partB, "Total amount of exemption claimed under section 10", 60));
        f.put("currentEmployerSalary", amount(partB, "salary received from current employer", 60));
        f.put("standardDeduction", amount(partB, "section 16\\(ia\\)", 40));
        f.put("entertainment", amount(partB, "section 16\\(ii\\)", 40));
        f.put("professionalTax", amount(partB, "section 16\\(iii\\)", 40));
        f.put("section16Total", amount(partB, "Total amount of deductions under section 16", 60));
        f.put("incomeFromSalary", amount(partB, "Income chargeable under the head", 80));
        f.put("houseProperty", signedAmount(partB, "house property reported", 80));
        f.put("otherSources", amount(partB, "Other Sources offered for TDS", 40));
        f.put("otherIncomeTotal", signedAmount(partB, "Total amount of other income reported by the employee", 60));
        f.put("grossTotalIncome", amount(partB, "Gross total income", 40));
        f.put("chapterViaTotal", amount(partB, "Aggregate of deductible amount under Chapter VI-A", 120));
        f.put("taxable", amount(partB, "Total taxable income", 40));
        f.put("tax", amount(partB, "Tax on total income", 40));
        f.put("rebate", amount(partB, "Rebate under section 87A", 40));
        f.put("surcharge", amount(partB, "Surcharge, wherever applicable", 40));
        f.put("cess", amount(partB, "Health and education cess", 40));
        f.put("taxPayable", amount(partB, "Tax payable \\(13\\+15\\+16-14\\)", 20));
        f.put("basic", amount(annexure, "Salary Basic", 30));
        f.put("hraReceived", amount(annexure, "House Rent Allowance", 30));
        f.put("special", amount(annexure, "Special Allowance", 30));
        f.put("form12Tds", amount(form12, "Tax Deducted from Salary of Employee u/s 192\\(1\\)", 30));

        ChapterSix chapter = chapterSix(partB);
        List<TdsQuarter> quarters = quarters(partA);
        BigDecimal tds = quarters.stream().map(TdsQuarter::taxDeducted).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ConsistencyCheck> checks = new ArrayList<>();
        Set<String> suspect = new HashSet<>();
        Set<String> verified = new HashSet<>();
        check(checks, suspect, verified, f, "Gross salary 1(d) = 17(1) + 17(2) + 17(3)",
                "grossTotal1d", sum(f, "salary", "perquisites", "profits"), "salary", "perquisites", "profits");
        check(checks, suspect, verified, f, "Salary from this employer = 1(d) - section 10 exemptions",
                "currentEmployerSalary", diff(f, "grossTotal1d", "exemptTotal"), "grossTotal1d", "exemptTotal");
        check(checks, suspect, verified, f, "Section 16 total = 4(a) + 4(b) + 4(c)",
                "section16Total", sum(f, "standardDeduction", "entertainment", "professionalTax"),
                "standardDeduction", "entertainment", "professionalTax");
        BigDecimal salaryHead = add(diff(f, "currentEmployerSalary", "section16Total"), value(f, "otherEmployer"));
        check(checks, suspect, verified, f, "Salary income = this employer + other employer - section 16",
                "incomeFromSalary", salaryHead, "currentEmployerSalary", "otherEmployer", "section16Total");
        check(checks, suspect, verified, f, "Other income total = house property + other sources",
                "otherIncomeTotal", sum(f, "houseProperty", "otherSources"), "houseProperty", "otherSources");
        check(checks, suspect, verified, f, "Gross total income = salary income + other income",
                "grossTotalIncome", sum(f, "incomeFromSalary", "otherIncomeTotal"), "incomeFromSalary", "otherIncomeTotal");
        checkChapter(checks, suspect, verified, f, chapter);
        check(checks, suspect, verified, f, "Taxable income = gross total income - Chapter VI-A",
                "taxable", diff(f, "grossTotalIncome", "chapterViaTotal"), "grossTotalIncome", "chapterViaTotal");
        BigDecimal payable = value(f, "tax") == null ? null
                : value(f, "tax").add(nz(value(f, "surcharge"))).add(nz(value(f, "cess"))).subtract(nz(value(f, "rebate")));
        check(checks, suspect, verified, f, "Tax payable = tax + surcharge + cess - rebate",
                "taxPayable", payable, "tax", "surcharge", "cess", "rebate");
        if (value(f, "form12Tds") != null && !quarters.isEmpty()) {
            boolean ok = value(f, "form12Tds").subtract(tds).abs().compareTo(TOLERANCE) <= 0;
            checks.add(new ConsistencyCheck("Part A TDS = Form 12BA tax deducted", ok, value(f, "form12Tds"), tds));
        }

        suspect.forEach(name -> f.computeIfPresent(name, (key, field) -> field.suspect()));
        verified.stream().filter(name -> !suspect.contains(name))
                .forEach(name -> f.computeIfPresent(name, (key, field) -> field.verified()));

        List<String> warnings = new ArrayList<>();
        if (optedOut == null) {
            warnings.add("The regime question was not found. The new regime is assumed because it is the default.");
        }
        if (periodFrom.value() != null && !periodFrom.value().startsWith("01-Apr")) {
            warnings.add("This Form 16 covers only part of the year (" + periodFrom.value() + " to " + periodTo.value() + ").");
        }
        if (value(f, "otherEmployer") != null && value(f, "otherEmployer").signum() > 0) {
            warnings.add("Salary from another employer is included. TDS from that employer is not on this Form 16, so the balance due is incomplete until you add it.");
        }
        if (value(f, "basic") == null) {
            warnings.add("Basic pay was not in the annexure, so employer NPS and HRA what-if amounts need that figure from you.");
        }
        checks.stream().filter(check -> !check.passed()).forEach(check ->
                warnings.add("Check failed: " + check.name() + ". Printed " + check.printed() + ", computed " + check.computed() + ". Please review those values."));
        if (value(f, "salary") == null || value(f, "taxable") == null) {
            warnings.add("Key salary figures were not found. This layout may be unsupported, so please enter the values manually.");
        }

        TaxProfile suggested = new TaxProfile(
                financialYear,
                AgeGroup.BELOW_60,
                true,
                null,
                newRegime ? Regime.NEW : Regime.OLD,
                new Income(
                        value(f, "salary"),
                        value(f, "perquisites"),
                        value(f, "profits"),
                        value(f, "otherEmployer"),
                        value(f, "basic"),
                        value(f, "hraReceived"),
                        BigDecimal.ZERO,
                        value(f, "hra"),
                        value(f, "lta"),
                        otherExemptions(f),
                        value(f, "professionalTax"),
                        value(f, "houseProperty"),
                        false,
                        value(f, "otherSources")
                ),
                new Deductions(
                        chapter.value("a"),
                        chapter.value("b"),
                        chapter.value("c"),
                        chapter.value("e"),
                        chapter.value("f"),
                        chapter.agniveer(),
                        chapter.value("g"),
                        chapter.value("h"),
                        chapter.value("k"),
                        chapter.value("l"),
                        BigDecimal.ZERO,
                        chapter.other(),
                        false,
                        false,
                        false
                ),
                tds,
                value(f, "taxPayable")
        );

        return new ExtractedForm16(
                Field.high(group(text, "(?m)^([^\\r\\n]+)\\RForm 16")),
                Field.high(group(partA, "\\b([A-Z]{4}\\d{5}[A-Z])\\b")),
                Field.high(group(partA, "PAN of the Deductor[\\s\\S]{0,500}?([A-Z]{5}\\d{4}[A-Z])")),
                employeeName,
                employeePan,
                mask(employeePan.value()),
                assessmentYear,
                Field.high(financialYear),
                periodFrom,
                periodTo,
                Field.high(group(text, "Certificate No\\.\\s*([A-Z0-9]+)")),
                optedOut == null ? Field.medium(newRegime) : Field.high(newRegime),
                f.get("salary"),
                f.get("perquisites"),
                f.get("profits"),
                f.get("otherEmployer"),
                f.get("hra"),
                f.get("lta"),
                f.get("standardDeduction"),
                f.get("professionalTax"),
                f.get("incomeFromSalary"),
                f.get("houseProperty"),
                f.get("otherSources"),
                f.get("grossTotalIncome"),
                chapter.field("a"),
                chapter.field("b"),
                chapter.field("c"),
                chapter.field("e"),
                chapter.field("f"),
                chapter.field("g"),
                chapter.field("h"),
                chapter.field("k"),
                chapter.field("l"),
                f.get("taxable"),
                f.get("tax"),
                f.get("rebate"),
                f.get("surcharge"),
                f.get("cess"),
                f.get("taxPayable"),
                Field.high(quarters.isEmpty() ? null : tds),
                f.get("basic"),
                f.get("hraReceived"),
                f.get("special"),
                Field.high(chapter.other()),
                quarters,
                List.copyOf(checks),
                List.copyOf(warnings),
                suggested
        );
    }

    static void checkChapter(List<ConsistencyCheck> checks, Set<String> suspect, Set<String> verified,
                                     Map<String, Field<BigDecimal>> f, ChapterSix chapter) {
        BigDecimal printed = value(f, "chapterViaTotal");
        if (printed == null || chapter.isEmpty()) {
            return;
        }
        BigDecimal computed = chapter.total();
        boolean ok = printed.subtract(computed).abs().compareTo(TOLERANCE) <= 0;
        checks.add(new ConsistencyCheck("Chapter VI-A total = sum of deductible amounts", ok, printed, computed));
        if (ok) {
            verified.add("chapterViaTotal");
            chapter.markVerified();
        } else {
            suspect.add("chapterViaTotal");
            chapter.markSuspect();
        }
    }

    static void check(List<ConsistencyCheck> checks, Set<String> suspect, Set<String> verified,
                              Map<String, Field<BigDecimal>> f, String name, String printedKey,
                              BigDecimal computed, String... parts) {
        BigDecimal printed = value(f, printedKey);
        if (printed == null || computed == null) {
            return;
        }
        boolean ok = printed.subtract(computed).abs().compareTo(TOLERANCE) <= 0;
        checks.add(new ConsistencyCheck(name, ok, printed, computed));
        Set<String> target = ok ? verified : suspect;
        target.add(printedKey);
        target.addAll(List.of(parts));
    }

    private static BigDecimal otherExemptions(Map<String, Field<BigDecimal>> f) {
        BigDecimal total = value(f, "exemptTotal");
        if (total == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal rest = total.subtract(nz(value(f, "hra"))).subtract(nz(value(f, "lta")));
        return rest.max(BigDecimal.ZERO);
    }

    private static String extract(byte[] pdf, String password) {
        if (pdf == null || pdf.length == 0) {
            throw new Form16ParseException("Choose a Form 16 PDF.");
        }
        try (PDDocument document = Loader.loadPDF(pdf, password == null ? "" : password)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        } catch (InvalidPasswordException exception) {
            throw new Form16PasswordException(password);
        } catch (IOException exception) {
            throw new Form16ParseException("The PDF could not be read.");
        }
    }

    private static ChapterSix chapterSix(String partB) {
        int start = partB.indexOf("Deductions under Chapter VI-A");
        int end = partB.indexOf("Aggregate of deductible amount");
        if (end < 0) {
            end = partB.indexOf("Total taxable income");
        }
        ChapterSix chapter = new ChapterSix();
        if (start < 0 || end <= start) {
            return chapter;
        }
        Matcher markers = Pattern.compile("\\(([a-n])\\)(.{0,500}?)(?=\\([a-n]\\)|$)", Pattern.DOTALL)
                .matcher(partB.substring(start, end));
        while (markers.find()) {
            String letter = markers.group(1);
            if (letter.equals("d") || letter.equals("m")) {
                continue;
            }
            BigDecimal deductible = lastMoney(markers.group(2));
            if (deductible != null) {
                chapter.put(letter, deductible);
            }
        }
        return chapter;
    }

    private static List<TdsQuarter> quarters(String partA) {
        List<TdsQuarter> quarters = new ArrayList<>();
        Matcher matcher = QUARTER.matcher(partA);
        while (matcher.find()) {
            quarters.add(new TdsQuarter(
                    "Q" + matcher.group(1),
                    decimal(matcher.group(2)),
                    decimal(matcher.group(3)),
                    decimal(matcher.group(4))
            ));
        }
        return List.copyOf(quarters);
    }

    private static Field<BigDecimal> amount(String text, String label, int window) {
        return Field.high(moneyAfter(text, label, window, false));
    }

    private static Field<BigDecimal> signedAmount(String text, String label, int window) {
        return Field.high(moneyAfter(text, label, window, true));
    }

    private static BigDecimal moneyAfter(String text, String label, int window, boolean signed) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        Matcher matcher = Pattern.compile(label, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(text);
        if (!matcher.find()) {
            return null;
        }
        int end = Math.min(text.length(), matcher.end() + window);
        String region = text.substring(matcher.end(), end);
        Matcher money = MONEY.matcher(region);
        if (!money.find()) {
            return null;
        }
        BigDecimal value = decimal(money.group());
        if (signed && money.start() > 0) {
            String before = region.substring(Math.max(0, money.start() - 2), money.start()).trim();
            if (before.endsWith("-") || before.endsWith("(")) {
                value = value.negate();
            }
        }
        return value;
    }

    private static BigDecimal lastMoney(String region) {
        Matcher matcher = MONEY.matcher(region);
        BigDecimal value = null;
        while (matcher.find()) {
            value = decimal(matcher.group());
        }
        return value;
    }

    static BigDecimal value(Map<String, Field<BigDecimal>> f, String key) {
        Field<BigDecimal> field = f.get(key);
        return field == null ? null : field.value();
    }

    static BigDecimal sum(Map<String, Field<BigDecimal>> f, String... keys) {
        BigDecimal total = BigDecimal.ZERO;
        boolean any = false;
        for (String key : keys) {
            BigDecimal value = value(f, key);
            if (value != null) {
                total = total.add(value);
                any = true;
            }
        }
        return any ? total : null;
    }

    static BigDecimal diff(Map<String, Field<BigDecimal>> f, String left, String right) {
        BigDecimal value = value(f, left);
        return value == null ? null : value.subtract(nz(value(f, right)));
    }

    private static BigDecimal add(BigDecimal left, BigDecimal right) {
        return left == null ? null : left.add(nz(right));
    }

    static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal decimal(String raw) {
        return new BigDecimal(raw.replace(",", ""));
    }

    static String group(String text, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static String secondGroup(String text, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        return matcher.find() ? matcher.group(2).trim() : null;
    }

    private static Boolean yesNo(String text, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).equalsIgnoreCase("Yes");
    }

    static String financialYear(String assessmentYear) {
        if (assessmentYear == null || assessmentYear.length() < 4) {
            return null;
        }
        int start = Integer.parseInt(assessmentYear.substring(0, 4)) - 1;
        return "fy" + start + "-" + String.format("%02d", (start + 1) % 100);
    }

    static String mask(String pan) {
        if (pan == null || pan.length() != 10) {
            return null;
        }
        return pan.substring(0, 5) + "****" + pan.charAt(9);
    }

    private static int indexOfEither(String text, String first, String second) {
        int at = text.indexOf(first);
        if (at >= 0) {
            return at;
        }
        return text.indexOf(second);
    }

    /** Chapter VI-A rows keyed by the Form 16 letter: a=80C, b=80CCC, c=80CCD(1), e=80CCD(1B), f=80CCD(2), g=80D, h=80E, i/j=80CCH, k=80G, l=80TTA, n=other. */
    static final class ChapterSix {
        private static final Set<String> OTHER = Set.of("n");
        private static final Set<String> AGNIVEER = Set.of("i", "j");

        private final Map<String, BigDecimal> values = new LinkedHashMap<>();
        private double confidence = 0.95;

        void put(String letter, BigDecimal value) {
            values.put(letter, value);
        }

        boolean isEmpty() {
            return values.isEmpty();
        }

        BigDecimal value(String letter) {
            return values.get(letter);
        }

        BigDecimal other() {
            return sum(OTHER);
        }

        BigDecimal agniveer() {
            return sum(AGNIVEER);
        }

        private BigDecimal sum(Set<String> letters) {
            return letters.stream().map(values::get).filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal total() {
            return values.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        void markVerified() {
            confidence = 0.99;
        }

        void markSuspect() {
            confidence = 0.5;
        }

        Field<BigDecimal> field(String letter) {
            BigDecimal value = values.get(letter);
            return new Field<>(value, value == null ? 0.0 : confidence);
        }
    }
}
