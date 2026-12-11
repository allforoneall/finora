package com.mark1.tax.planner.ai;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads intent, amount and duration from a plain-language question with fixed rules, so the result is predictable. */
public final class QuestionParser {

    /** {@code PLAN} is a whole-picture plan for salary and savings, detected by {@code ProfileReader}, not here. */
    public enum Intent { NEED_MONEY, WITHDRAW, INVEST, EXPLAIN, PLAN }

    public record Parsed(Intent intent, BigDecimal amount, Integer months) {
    }

    private static final Pattern DURATION = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(years?|yrs?|y\\b|months?|mos?\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT = Pattern.compile(
            "(?:₹|rs\\.?|inr)?\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(crores?|cr\\b|lakhs?|lacs?|l\\b|k\\b|thousand)?",
            Pattern.CASE_INSENSITIVE);

    private static final List<String> NEED = List.of("need money", "need cash", "need funds", "need ₹", "need rs", "need inr",
            "loan", "borrow", "emi", "urgent", "emergency", "pay for", "afford", "arrange", "need to pay", "i need");
    private static final List<String> WITHDRAW = List.of("withdraw", "redeem", "redemption", "sell", "cash out", "liquidate",
            "take out", "exit my", "book profit");
    private static final List<String> INVEST = List.of("invest", "sip", "where should i put", "where to put", "save for",
            "grow my", "park", "deploy", "allocate", "lump sum", "lumpsum");

    private QuestionParser() {
    }

    public static Parsed parse(String question) {
        String text = question.toLowerCase(Locale.ROOT).replace('–', '-');
        Integer months = null;
        Matcher d = DURATION.matcher(text);
        String rest = text;
        if (d.find()) {
            double n = Double.parseDouble(d.group(1));
            months = (int) Math.round(d.group(2).startsWith("y") ? n * 12 : n);
            rest = text.substring(0, d.start()) + " " + text.substring(d.end());
        }
        return new Parsed(intent(text), amount(rest), months);
    }

    static Intent intent(String text) {
        boolean explain = text.startsWith("what is") || text.startsWith("what's") || text.startsWith("explain")
                || text.startsWith("how does") || text.startsWith("how is") || text.startsWith("why ");
        int withdraw = score(text, WITHDRAW);
        int invest = score(text, INVEST);
        int need = score(text, NEED);
        if (explain && withdraw + invest + need <= 1 && !text.contains("should i")) {
            return Intent.EXPLAIN;
        }
        if (withdraw > 0 && withdraw >= need && withdraw >= invest) {
            return Intent.WITHDRAW;
        }
        if (invest > 0 && invest >= need) {
            return Intent.INVEST;
        }
        if (need > 0) {
            return Intent.NEED_MONEY;
        }
        return Intent.EXPLAIN;
    }

    private static int score(String text, List<String> words) {
        return (int) words.stream().filter(text::contains).count();
    }

    static BigDecimal amount(String text) {
        Matcher m = AMOUNT.matcher(text);
        BigDecimal best = null;
        while (m.find()) {
            String digits = m.group(1).replace(",", "");
            if (digits.isEmpty()) {
                continue;
            }
            BigDecimal value = new BigDecimal(digits);
            String unit = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
            if (unit.startsWith("cr")) {
                value = value.multiply(new BigDecimal("10000000"));
            } else if (unit.startsWith("la") || unit.equals("l")) {
                value = value.multiply(new BigDecimal("100000"));
            } else if (unit.equals("k") || unit.equals("thousand")) {
                value = value.multiply(new BigDecimal("1000"));
            } else if (value.compareTo(new BigDecimal("500")) < 0) {
                continue;
            }
            if (best == null || value.compareTo(best) > 0) {
                best = value;
            }
        }
        return best == null ? null : best.setScale(0, java.math.RoundingMode.HALF_UP);
    }
}
