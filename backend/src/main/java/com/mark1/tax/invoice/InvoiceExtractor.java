package com.mark1.tax.invoice;

import com.mark1.tax.form16.Field;
import com.mark1.tax.form16.Form16ParseException;
import com.mark1.tax.form16.Form16PasswordException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class InvoiceExtractor {

    private static final Pattern AMOUNT = Pattern.compile("(?<![\\d.])(\\d{1,3}(?:,\\d{2,3})+|\\d+)(\\.\\d{1,2})?(?![\\d%])");
    private static final Pattern WORD_NPS = Pattern.compile("\\b(nps|pran)\\b");
    private static final Pattern SECTION_80D = Pattern.compile("\\b80d\\b");
    private static final Pattern SECTION_80E = Pattern.compile("\\b80e\\b");
    private static final Pattern PERCENT = Pattern.compile("\\d+(?:\\.\\d+)?\\s*%");
    private static final String DATE = "(\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{4}|\\d{1,2}[- ][A-Za-z]{3,9}[- ,]+\\d{4}|\\d{4}-\\d{2}-\\d{2})";
    private static final Pattern LABELLED_DATE = Pattern.compile("(?i)(?:invoice|bill|receipt|payment|txn|transaction)?\\s*date\\s*(?:of\\s+\\w+\\s*)?[:\\-]?\\s*" + DATE);
    private static final Pattern ANY_DATE = Pattern.compile(DATE);
    private static final Pattern INVOICE_NUMBER = Pattern.compile(
            "(?i)(?:invoice|bill|receipt|policy)\\s*(?:no|number|#)\\.?\\s*[:\\-]?\\s*([A-Z0-9][A-Z0-9/\\-]{2,40})");
    private static final List<String> STRONG_TOTALS = List.of(
            "grand total", "total amount payable", "amount payable", "net payable", "total premium",
            "total amount paid", "amount paid", "invoice total", "total invoice value", "net amount");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            formatter("d-M-uuuu"), formatter("d/M/uuuu"), formatter("d.M.uuuu"),
            formatter("d-MMM-uuuu"), formatter("d MMM uuuu"), formatter("d MMMM uuuu"),
            formatter("d-MMMM-uuuu"), formatter("d MMM, uuuu"), formatter("uuuu-MM-dd"));

    public InvoiceDraft extract(byte[] pdf, String password) {
        return extractText(text(pdf, password));
    }

    public InvoiceDraft extractText(String text) {
        if (text == null || text.isBlank()) {
            throw new Form16ParseException("No text could be read from this invoice. If it is a photo or scan, enter the details manually.");
        }
        List<String> warnings = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);

        Matcher gstinMatcher = Gstin.PATTERN.matcher(text.toUpperCase(Locale.ROOT));
        String gstin = gstinMatcher.find() ? gstinMatcher.group(1) : null;
        boolean gstinValid = Gstin.isValid(gstin);
        if (gstin != null && !gstinValid) {
            warnings.add("The GSTIN " + gstin + " fails its check digit. Check it against the invoice.");
        }

        Field<BigDecimal> amount = total(text);
        if (amount.value() == null) {
            warnings.add("The total was not found. Enter the amount you paid.");
        }
        InvoiceCategory category = category(lower);
        if (category == InvoiceCategory.OTHER) {
            warnings.add("This does not look like a purchase that reduces income tax. GST paid on personal purchases cannot be claimed back by individuals.");
        }
        if (category == InvoiceCategory.UTILITY || category == InvoiceCategory.PHONE_INTERNET) {
            warnings.add("Utility, phone and internet bills don't reduce income tax. A phone or internet reimbursement from your employer is tax-free, though.");
        }
        if (category == InvoiceCategory.EV_LOAN_INTEREST) {
            warnings.add("Electric-vehicle loan interest counts only if the loan was sanctioned between 1 April 2019 and 31 March 2023.");
        }
        if (category == InvoiceCategory.TUITION_FEES) {
            warnings.add("Only the tuition fee part counts. Development, transport, and other fees do not.");
        }
        if (category == InvoiceCategory.DONATION) {
            warnings.add("Check the receipt says whether the donation is 50% or 100% deductible, and whether the 10% income limit applies.");
        }

        return new InvoiceDraft(
                Field.medium(seller(text)),
                gstin == null ? new Field<>(null, 0.0) : gstinValid ? Field.high(gstin) : Field.low(gstin),
                gstinValid,
                Field.medium(group(INVOICE_NUMBER, text)),
                date(text),
                amount,
                gst(text),
                category == InvoiceCategory.OTHER ? Field.low(category) : Field.medium(category),
                List.copyOf(warnings)
        );
    }

    private static String text(byte[] pdf, String password) {
        if (pdf == null || pdf.length == 0) {
            throw new Form16ParseException("Choose an invoice PDF.");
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

    static InvoiceCategory category(String lower) {
        if (lower.contains("preventive")) {
            return InvoiceCategory.PREVENTIVE_CHECKUP;
        }
        if (lower.contains("health insurance") || lower.contains("mediclaim") || lower.contains("family floater")
                || SECTION_80D.matcher(lower).find()) {
            return lower.contains("parent") || lower.contains("father") || lower.contains("mother")
                    ? InvoiceCategory.HEALTH_INSURANCE_PARENTS
                    : InvoiceCategory.HEALTH_INSURANCE_SELF;
        }
        if (lower.contains("health check")) {
            return InvoiceCategory.PREVENTIVE_CHECKUP;
        }
        if (lower.contains("life insurance") || lower.contains("term plan") || lower.contains("term insurance")) {
            return InvoiceCategory.LIFE_INSURANCE;
        }
        if (lower.contains("tuition")) {
            return InvoiceCategory.TUITION_FEES;
        }
        if (lower.contains("education loan") || SECTION_80E.matcher(lower).find()) {
            return InvoiceCategory.EDUCATION_LOAN_INTEREST;
        }
        if (lower.contains("home loan") || lower.contains("housing loan")) {
            return lower.contains("principal") && !lower.contains("interest")
                    ? InvoiceCategory.HOME_LOAN_PRINCIPAL
                    : InvoiceCategory.HOME_LOAN_INTEREST;
        }
        if (lower.contains("national pension") || WORD_NPS.matcher(lower).find()) {
            return InvoiceCategory.NPS;
        }
        if (lower.contains("electric vehicle") || lower.contains("80eeb")) {
            return InvoiceCategory.EV_LOAN_INTEREST;
        }
        if (lower.contains("political party") || lower.contains("electoral trust") || lower.contains("80ggc")) {
            return InvoiceCategory.POLITICAL_DONATION;
        }
        if (lower.contains("80gga") || lower.contains("scientific research") || lower.contains("rural development")) {
            return InvoiceCategory.RESEARCH_DONATION;
        }
        if (lower.contains("interest certificate") || lower.contains("interest earned") || lower.contains("interest paid on deposit")) {
            return lower.contains("fixed deposit") || lower.contains("term deposit") || lower.contains("recurring deposit")
                    ? InvoiceCategory.DEPOSIT_INTEREST
                    : InvoiceCategory.SAVINGS_INTEREST;
        }
        if (lower.contains("disability") && (lower.contains("rehabilitation") || lower.contains("therapy") || lower.contains("80dd"))) {
            return InvoiceCategory.DISABLED_DEPENDENT;
        }
        if (lower.contains("donation") || lower.contains("80g")) {
            return InvoiceCategory.DONATION;
        }
        if (lower.contains("rent receipt") || lower.contains("house rent") || lower.contains("rent for the month")) {
            return InvoiceCategory.RENT;
        }
        if (lower.contains("electricity") || lower.contains("units consumed") || lower.contains("water charges")
                || lower.contains("water bill") || lower.contains("gas bill") || lower.contains("piped natural gas")) {
            return InvoiceCategory.UTILITY;
        }
        if (lower.contains("broadband") || lower.contains("postpaid") || lower.contains("internet")
                || lower.contains("mobile bill") || lower.contains("telephone bill")) {
            return InvoiceCategory.PHONE_INTERNET;
        }
        return InvoiceCategory.OTHER;
    }

    private static Field<BigDecimal> total(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String label : STRONG_TOTALS) {
            BigDecimal value = amountAfter(text, lower, label);
            if (value != null) {
                return new Field<>(value, 0.85);
            }
        }
        BigDecimal generic = amountAfter(text, lower, "total");
        if (generic != null) {
            return new Field<>(generic, 0.6);
        }
        BigDecimal largest = null;
        Matcher matcher = AMOUNT.matcher(PERCENT.matcher(text).replaceAll(" "));
        while (matcher.find()) {
            if (matcher.group(2) == null) {
                continue;
            }
            BigDecimal value = decimal(matcher.group(1) + matcher.group(2));
            if (largest == null || value.compareTo(largest) > 0) {
                largest = value;
            }
        }
        return largest == null ? new Field<>(null, 0.0) : Field.low(largest);
    }

    private static Field<BigDecimal> gst(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        BigDecimal igst = amountAfter(text, lower, "igst");
        BigDecimal cgst = amountAfter(text, lower, "cgst");
        BigDecimal sgst = amountAfter(text, lower, "sgst");
        if (sgst == null) {
            sgst = amountAfter(text, lower, "utgst");
        }
        BigDecimal total = BigDecimal.ZERO;
        boolean found = false;
        for (BigDecimal part : new BigDecimal[]{igst, cgst, sgst}) {
            if (part != null) {
                total = total.add(part);
                found = true;
            }
        }
        return found ? Field.medium(total) : new Field<>(null, 0.0);
    }

    /** Last amount on the label's line, else the first amount on the next line. Percent rates are ignored. */
    private static BigDecimal amountAfter(String text, String lower, String label) {
        int at = lower.indexOf(label);
        while (at >= 0) {
            int lineEnd = text.indexOf('\n', at);
            String line = text.substring(at + label.length(), lineEnd < 0 ? text.length() : lineEnd);
            BigDecimal value = lastAmount(line);
            if (value == null && lineEnd >= 0) {
                int nextEnd = text.indexOf('\n', lineEnd + 1);
                value = firstAmount(text.substring(lineEnd + 1, nextEnd < 0 ? text.length() : nextEnd));
            }
            if (value != null && value.signum() > 0) {
                return value;
            }
            at = lower.indexOf(label, at + label.length());
        }
        return null;
    }

    private static BigDecimal lastAmount(String region) {
        Matcher matcher = AMOUNT.matcher(PERCENT.matcher(region).replaceAll(" "));
        BigDecimal value = null;
        while (matcher.find()) {
            value = decimal(matcher.group(1) + (matcher.group(2) == null ? "" : matcher.group(2)));
        }
        return value;
    }

    private static BigDecimal firstAmount(String region) {
        Matcher matcher = AMOUNT.matcher(PERCENT.matcher(region).replaceAll(" "));
        return matcher.find()
                ? decimal(matcher.group(1) + (matcher.group(2) == null ? "" : matcher.group(2)))
                : null;
    }

    private static Field<LocalDate> date(String text) {
        Matcher labelled = LABELLED_DATE.matcher(text);
        if (labelled.find()) {
            LocalDate value = parseDate(labelled.group(1));
            if (value != null) {
                return Field.high(value);
            }
        }
        Matcher any = ANY_DATE.matcher(text);
        while (any.find()) {
            LocalDate value = parseDate(any.group(1));
            if (value != null) {
                return Field.low(value);
            }
        }
        return new Field<>(null, 0.0);
    }

    static LocalDate parseDate(String raw) {
        String cleaned = raw.trim().replaceAll("\\s+", " ");
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(cleaned, format);
            } catch (DateTimeParseException ignored) {
                // try the next layout
            }
        }
        return null;
    }

    private static String seller(String text) {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (trimmed.length() < 4 || !trimmed.matches(".*[A-Za-z]{3,}.*")) {
                continue;
            }
            if (lower.matches("(tax invoice|invoice|receipt|bill of supply|original for recipient|duplicate|page \\d+.*)")) {
                continue;
            }
            return trimmed.length() > 200 ? trimmed.substring(0, 200) : trimmed;
        }
        return null;
    }

    private static String group(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static BigDecimal decimal(String raw) {
        return new BigDecimal(raw.replace(",", ""));
    }

    private static DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
    }
}
