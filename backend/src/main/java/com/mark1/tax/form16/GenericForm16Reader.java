package com.mark1.tax.form16;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.mark1.tax.form16.Form16Parser.group;
import static com.mark1.tax.form16.Form16Parser.nz;
import static com.mark1.tax.form16.Form16Parser.sum;
import static com.mark1.tax.form16.Form16Parser.value;

/**
 * Reads a Form 16 by its printed labels wherever they sit. Rule 31 fixes the wording of Part B, but each employer's
 * payroll software lays it out differently, so this is the fallback when neither the TRACES nor the AFCAO layout fits.
 * The Part B arithmetic then confirms or flags what was found, and missing totals are worked out from their parts.
 */
final class GenericForm16Reader {

    /**
     * An amount such as {@code 1,16,668.00}, {@code 75000} or {@code Rs. 2,500}, but not the digits of a section
     * ({@code 17(1)}, {@code 80C}), a formula ({@code (13+15+16-14)}), a rate ({@code 4%}) or a year ({@code 2025-26}).
     */
    static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\w)])(-\\s?)?(?:(?:\\u20B9|Rs\\.?|INR)\\s?)?(?<![\\w(+/,])(?<![\\d)]-)(?<!\\d\\.)"
                    + "(\\d{1,3}(?:,\\d{2,3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)(?![\\w()+/%,-]|\\.\\d)");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    /** Chapter VI-A rows in the TRACES lettering; the order matters because 80C is a prefix of 80CCD. */
    private static final List<String[]> CHAPTER = List.of(
            new String[]{"e", "80\\s?CCD\\s*\\(\\s*1B\\s*\\)"},
            new String[]{"f", "80\\s?CCD\\s*\\(\\s*2\\s*\\)"},
            new String[]{"c", "80\\s?CCD\\s*\\(\\s*1\\s*\\)"},
            new String[]{"i", "80\\s?CCH"},
            new String[]{"b", "80\\s?CCC"},
            new String[]{"a", "80\\s?C(?![A-Z])"},
            new String[]{"n", "80\\s?(?:DDB|DD|U|EEA|EEB|EE|GGA|GGC|GG|TTB|CCG|QQB|RRB)(?![A-Z])"},
            new String[]{"g", "80\\s?D(?![A-Z])"},
            new String[]{"h", "80\\s?E(?![A-Z])"},
            new String[]{"k", "80\\s?G(?![A-Z])"},
            new String[]{"l", "80\\s?TTA"});

    private GenericForm16Reader() {
    }

    /** Null when not a single salary, tax or TDS figure could be found. */
    static ExtractedForm16 read(String text) {
        return read(text, null);
    }

    /**
     * With a learned format, each figure is first looked for under the exact caption that layout prints, and the
     * general labels are used only for figures the format has no caption for.
     */
    static ExtractedForm16 read(String text, LearnedFormat format) {
        Lookup lines = new Lookup(text.lines().toList(), format);
        Map<String, Field<BigDecimal>> f = new LinkedHashMap<>();
        put(f, "salary", lines, "17\\s*\\(\\s*1\\s*\\)", "salary as per (?:the )?provisions");
        put(f, "perquisites", lines, "17\\s*\\(\\s*2\\s*\\)", "value of perquisites");
        put(f, "profits", lines, "17\\s*\\(\\s*3\\s*\\)", "profits in lieu of salary");
        put(f, "grossTotal1d", lines, "total gross salary", "\\bgross salary\\b");
        put(f, "otherEmployer", lines, "other employer");
        put(f, "lta", lines, "10\\s*\\(\\s*5\\s*\\)", "leave travel (?:concession|allowance)");
        put(f, "hra", lines, "10\\s*\\(\\s*13A\\s*\\)", "house rent allowance[^\\n]*exempt");
        put(f, "exemptTotal", lines, "total (?:amount of )?exemptions?", "exempt(?:ion)?s? claimed (?:under|u/s)");
        put(f, "currentEmployerSalary", lines, "salary received from current employer", "total salary received");
        put(f, "standardDeduction", lines, "standard deduction", "16\\s*\\(\\s*ia\\s*\\)");
        put(f, "entertainment", lines, "entertainment allowance", "16\\s*\\(\\s*ii\\s*\\)");
        put(f, "professionalTax", lines, "tax on employment", "professional tax", "16\\s*\\(\\s*iii\\s*\\)");
        put(f, "section16Total", lines, "total (?:amount of )?deductions? (?:under|u/s) (?:section )?16");
        put(f, "incomeFromSalary", lines, "income chargeable under (?:the )?head\\W*salar", "income under the head\\W*salar",
                "income from salar(?:y|ies)", "net salary");
        f.put("houseProperty", Field.high(lines.find("houseProperty", true, "house property")));
        put(f, "otherSources", lines, "other sources");
        f.put("otherIncomeTotal", Field.high(lines.find("otherIncomeTotal", true, "total (?:amount of )?other income")));
        put(f, "grossTotalIncome", lines, "gross total income");
        put(f, "chapterViaTotal", lines, "aggregate of (?:the )?deductible", "aggregate (?:admissible )?deductions",
                "total deductions? under chapter\\s*vi-?a", "total (?:of )?chapter\\s*vi-?a");
        put(f, "taxable", lines, "total taxable income", "net taxable income", "(?<!gross\\s)(?<!on\\s)\\btotal income",
                "(?<!on\\s)taxable income");
        put(f, "tax", lines, "tax on (?:total|taxable) income", "income tax on");
        put(f, "rebate", lines, "87\\s*A");
        put(f, "surcharge", lines, "surcharge");
        put(f, "cess", lines, "education cess", "\\bcess\\b");
        put(f, "taxPayable", lines, "total tax payable", "tax payable(?!\\s*/)(?!\\s*or\\b)");
        put(f, "basic", lines, "^\\W*(?:\\([a-z]\\)\\s*)?(?:salary\\s+)?basic(?:\\s+(?:salary|pay))?\\b");
        put(f, "hraReceived", lines, "^\\W*(?:\\([a-z]\\)\\s*)?(?:house rent allowance|hra)\\b(?![^\\n]*(?:10\\s*\\(|exempt))");
        put(f, "special", lines, "special allowance");
        Form16Parser.ChapterSix chapter = chapter(lines.lines);

        List<TdsQuarter> quarters = Form16Parser.quarters(text);
        Field<BigDecimal> tds = quarters.isEmpty()
                ? Field.medium(lines.find("tds", false, "tax deducted at source", "(?:192|392)\\s*\\(\\s*1\\s*\\)",
                        "(?:section|u/s|sec\\.?)\\s*392\\b", "total tds", "tds deducted", "tax deducted from salary"))
                : Field.high(quarters.stream().map(TdsQuarter::taxDeducted).reduce(BigDecimal.ZERO, BigDecimal::add));

        List<ConsistencyCheck> checks = new ArrayList<>();
        Set<String> suspect = new HashSet<>();
        Set<String> verified = new HashSet<>();
        Form16Parser.partBChecks(checks, suspect, verified, f, chapter);
        Form16Parser.mark(f, suspect, verified);
        suspect.forEach(lines.captions::remove);
        if (!quarters.isEmpty()) {
            lines.captions.remove("tds");
        }
        List<String> derived = derive(f, chapter);

        boolean salaryFound = value(f, "salary") != null || value(f, "incomeFromSalary") != null
                || value(f, "grossTotalIncome") != null || value(f, "taxable") != null;
        if (!salaryFound && tds.value() == null && value(f, "taxPayable") == null) {
            return null;
        }

        List<String> warnings = new ArrayList<>();
        Field<Boolean> newRegime = Form16Parser.regime(optedOut(text), f, chapter, warnings);
        String layout;
        if (salaryFound && format != null) {
            layout = ExtractedForm16.LAYOUT_LEARNED;
        } else if (salaryFound) {
            layout = ExtractedForm16.LAYOUT_GENERIC;
            warnings.add("This employer's layout was read by matching the printed labels. Check the figures against your Form 16.");
        } else {
            layout = ExtractedForm16.LAYOUT_PART_A_ONLY;
            warnings.add("This PDF has only Part A, the TDS certificate from TRACES, so only your TDS was read."
                    + " Upload Part B from your employer for the salary breakup, or enter your salary in Income.");
        }
        if (salaryFound && Form16Document.isForm130(text)) {
            warnings.add(Form16Document.FORM_130_NOTE);
        }
        if (!derived.isEmpty()) {
            warnings.add("Not printed, so worked out from the other figures: " + String.join(", ", derived) + ".");
        }
        if (salaryFound && quarters.isEmpty() && tds.value() != null) {
            warnings.add("This PDF has no Part A, so the TDS figure is the employer's own. Check it against Form 26AS"
                    + " on incometax.gov.in; if they differ, Form 26AS is what counts.");
        }
        if (value(f, "otherEmployer") != null && value(f, "otherEmployer").signum() > 0) {
            warnings.add("Salary from another employer is included. TDS from that employer is not on this Form 16, so the balance due is incomplete until you add it.");
        }
        Form16Parser.failedCheckWarnings(checks, warnings);

        String year = year(text);
        Form16Parser.Identity identity = new Form16Parser.Identity(
                Field.medium(employer(text)),
                Field.high(group(text, "\\b([A-Z]{4}\\d{5}[A-Z])\\b")),
                Field.medium(group(text, "PAN of (?:the )?(?:Deductor|Employer|DEDUCTOR|EMPLOYER)[\\s\\S]{0,200}?\\b([A-Z]{5}\\d{4}[A-Z])\\b")),
                Field.medium(group(text, "(?im)(?:name of (?:the )?employee|employee name)\\s*:?[ \\t]*([A-Za-z][A-Za-z .]{2,60}?)[ \\t]*$")),
                Field.medium(group(text, "(?:PAN of (?:the )?(?:Employee|EMPLOYEE|employee)|(?:Employee|EMPLOYEE)(?:'s)? PAN)[\\s\\S]{0,200}?\\b([A-Z]{5}\\d{4}[A-Z])\\b")),
                Field.medium(group(text, "(?i)(?:assessment year|\\bA\\.?Y\\.?)\\s*:?\\s*(\\d{4}\\s*-\\s*\\d{2,4})")),
                Field.medium(year),
                Field.medium(periodDate(text, 1)),
                Field.medium(periodDate(text, 2)),
                Field.medium(group(text, "(?i)certificate (?:no|number)\\.?\\s*:?\\s*([A-Z0-9]{5,})")));
        String formatCase = ExtractedForm16.LAYOUT_LEARNED.equals(layout) ? format.formatCase() : Form16Case.CASE_3;
        return Form16Parser.assemble(layout, formatCase, lines.captions, identity, f, chapter, quarters, tds, newRegime,
                checks, warnings);
    }

    /** True when every caption of the format is printed in the PDF. */
    static boolean fits(List<String> normalisedLines, LearnedFormat format) {
        return !format.captions().isEmpty() && normalisedLines.containsAll(format.captions().values());
    }

    /** Fills totals that were not printed from their printed parts, and names what was filled. */
    private static List<String> derive(Map<String, Field<BigDecimal>> f, Form16Parser.ChapterSix chapter) {
        List<String> derived = new ArrayList<>();
        if (value(f, "salary") == null && value(f, "grossTotal1d") != null) {
            f.put("salary", Field.medium(value(f, "grossTotal1d").subtract(nz(value(f, "perquisites"))).subtract(nz(value(f, "profits")))));
            derived.add("salary under section 17(1)");
        }
        if (value(f, "incomeFromSalary") == null && value(f, "salary") != null) {
            BigDecimal fromEmployer = value(f, "currentEmployerSalary");
            if (fromEmployer == null) {
                BigDecimal gross = value(f, "grossTotal1d") != null ? value(f, "grossTotal1d") : sum(f, "salary", "perquisites", "profits");
                BigDecimal exempt = value(f, "exemptTotal") != null ? value(f, "exemptTotal") : nz(sum(f, "hra", "lta"));
                fromEmployer = gross.subtract(exempt);
            }
            BigDecimal section16 = value(f, "section16Total") != null ? value(f, "section16Total")
                    : nz(sum(f, "standardDeduction", "entertainment", "professionalTax"));
            f.put("incomeFromSalary", Field.medium(fromEmployer.add(nz(value(f, "otherEmployer"))).subtract(section16)));
            derived.add("income from salary");
        }
        if (value(f, "grossTotalIncome") == null && value(f, "incomeFromSalary") != null) {
            BigDecimal other = value(f, "otherIncomeTotal") != null ? value(f, "otherIncomeTotal") : nz(sum(f, "houseProperty", "otherSources"));
            f.put("grossTotalIncome", Field.medium(value(f, "incomeFromSalary").add(other)));
            derived.add("gross total income");
        }
        if (value(f, "taxable") == null && value(f, "grossTotalIncome") != null) {
            BigDecimal deductions = value(f, "chapterViaTotal") != null ? value(f, "chapterViaTotal") : chapter.total();
            f.put("taxable", Field.medium(value(f, "grossTotalIncome").subtract(deductions).max(BigDecimal.ZERO)));
            derived.add("taxable income");
        }
        return derived;
    }

    private static Form16Parser.ChapterSix chapter(List<String> lines) {
        Form16Parser.ChapterSix chapter = new Form16Parser.ChapterSix();
        BigDecimal other = null;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("total") || lower.contains("aggregate")) {
                continue;
            }
            for (String[] row : CHAPTER) {
                Matcher matcher = Pattern.compile("(?<!\\d)" + row[1], Pattern.CASE_INSENSITIVE).matcher(line);
                if (!matcher.find()) {
                    continue;
                }
                BigDecimal amount = amountAfter(lines, i, matcher.end(), false);
                if (amount != null) {
                    if (row[0].equals("n")) {
                        other = nz(other).add(amount);
                    } else if (chapter.value(row[0]) == null) {
                        chapter.put(row[0], amount);
                    }
                }
                break;
            }
        }
        if (other != null) {
            chapter.put("n", other);
        }
        return chapter;
    }

    private static void put(Map<String, Field<BigDecimal>> f, String key, Lookup lines, String... labels) {
        f.put(key, Field.high(lines.find(key, false, labels)));
    }

    /** Finds figures by caption or label and remembers the caption each one was printed under. */
    private static final class Lookup {
        final List<String> lines;
        final LearnedFormat format;
        final Map<String, String> captions = new LinkedHashMap<>();
        private List<String> normalised;

        Lookup(List<String> lines, LearnedFormat format) {
            this.lines = lines;
            this.format = format;
        }

        /** The last amount after the first label that has one, on its line or on a following line of bare numbers. */
        BigDecimal find(String key, boolean signed, String... labels) {
            String learned = format == null ? null : format.captions().get(key);
            if (learned != null) {
                List<String> normal = normalised();
                for (int i = 0; i < lines.size(); i++) {
                    if (!normal.get(i).equals(learned)) {
                        continue;
                    }
                    Matcher letter = LETTER.matcher(lines.get(i));
                    BigDecimal amount = amountAfter(lines, i, letter.find() ? letter.start() : 0, signed);
                    if (amount != null) {
                        captions.put(key, learned);
                        return amount;
                    }
                }
            }
            for (String label : labels) {
                Pattern pattern = Pattern.compile(label, Pattern.CASE_INSENSITIVE);
                for (int i = 0; i < lines.size(); i++) {
                    Matcher matcher = pattern.matcher(lines.get(i));
                    if (!matcher.find()) {
                        continue;
                    }
                    BigDecimal amount = amountAfter(lines, i, matcher.end(), signed);
                    if (amount != null) {
                        String caption = Captions.safe(lines.get(i));
                        if (caption != null) {
                            captions.put(key, caption);
                        }
                        return amount;
                    }
                }
            }
            return null;
        }

        private List<String> normalised() {
            if (normalised == null) {
                normalised = lines.stream().map(Captions::normalise).toList();
            }
            return normalised;
        }
    }

    private static BigDecimal amountAfter(List<String> lines, int at, int from, boolean signed) {
        BigDecimal amount = lastAmount(lines.get(at).substring(from), signed);
        if (amount == null && at + 1 < lines.size() && letters(lines.get(at + 1)) <= 3) {
            amount = lastAmount(lines.get(at + 1), signed);
        }
        return amount;
    }

    static BigDecimal lastAmount(String region, boolean signed) {
        Matcher matcher = AMOUNT.matcher(region);
        BigDecimal amount = null;
        while (matcher.find()) {
            BigDecimal value = new BigDecimal(matcher.group(2).replace(",", ""));
            amount = signed && matcher.group(1) != null ? value.negate() : value;
        }
        return amount;
    }

    private static long letters(String line) {
        return LETTER.matcher(line).results().count();
    }

    /** {@code true} when the employee opted out of the new regime, null when the PDF does not say. */
    private static Boolean optedOut(String text) {
        String answer = group(text, "(?i)115BAC[^\\n?]{0,60}\\?\\s*:?\\s*(yes|no)\\b");
        if (answer != null) {
            return answer.equalsIgnoreCase("yes");
        }
        answer = group(text, "(?i)opted for old (?:tax )?regime\\s*:?\\s*(yes|no)\\b");
        if (answer != null) {
            return answer.equalsIgnoreCase("yes");
        }
        answer = group(text, "(?i)\\bregime\\s*(?:opted|chosen|selected)?\\s*:\\s*(old|new)\\b");
        return answer == null ? null : answer.equalsIgnoreCase("old");
    }

    /**
     * The year as {@code fy2025-26}, from the assessment year or the financial year printed, or as {@code ty2026-27}
     * from the tax year that Form 130 under the Income-tax Act, 2025 prints instead.
     */
    private static String year(String text) {
        String ty = group(text, "(?i)\\btax year\\s*:?\\s*(\\d{4})\\s*-\\s*\\d{2,4}");
        if (ty != null && Integer.parseInt(ty) >= 2026) {
            int start = Integer.parseInt(ty);
            return "ty" + start + "-" + String.format("%02d", (start + 1) % 100);
        }
        String ay = group(text, "(?i)(?:assessment year|\\bA\\.?Y\\.?)\\s*:?\\s*(\\d{4})\\s*-\\s*\\d{2,4}");
        String fy = group(text, "(?i)(?:financial year|\\bF\\.?Y\\.?)\\s*:?\\s*(\\d{4})\\s*-\\s*\\d{2,4}");
        Integer start = ay != null ? Integer.valueOf(Integer.parseInt(ay) - 1) : fy != null ? Integer.valueOf(fy) : null;
        return start == null ? null : "fy" + start + "-" + String.format("%02d", (start + 1) % 100);
    }

    private static String employer(String text) {
        String name = group(text, "(?i)name (?:and address )?of (?:the )?(?:employer|deductor)\\s*:?[ \\t]*([^\\r\\n]{3,80})");
        return name == null || name.toLowerCase(java.util.Locale.ROOT).contains("employee") ? null : name.trim();
    }

    private static String periodDate(String text, int which) {
        Matcher matcher = Pattern.compile("(?i)period[^\\n]{0,60}?(\\d{2}[-/.][A-Za-z0-9]{2,3}[-/.]\\d{4})[^\\n]{0,20}?(\\d{2}[-/.][A-Za-z0-9]{2,3}[-/.]\\d{4})")
                .matcher(text);
        return matcher.find() ? matcher.group(which) : null;
    }
}
