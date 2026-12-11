package com.mark1.tax.planner.money;

import com.mark1.tax.planner.portfolio.Portfolio.RiskLevel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads salary, spending, savings, SIPs, EMIs and age out of a free-text question with fixed rules. Each amount goes to
 * the label written closest to it, so "12L in my account, salary of 150k in hand, invest 55k in MF" splits correctly.
 */
public final class ProfileReader {

    enum Kind { SALARY, EXPENSES, SIP, EMI, SAVINGS }

    private static final Pattern AMOUNT = Pattern.compile(
            "(?:₹|rs\\.?|inr)?\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(crores?|cr\\b|lakhs?|lacs?|lpa\\b|l\\b|k\\b|thousand)?");
    private static final Map<Kind, Pattern> LABELS = new EnumMap<>(Map.of(
            Kind.SALARY, Pattern.compile("\\b(salary|in[- ]?hand|take[- ]home|income|earn\\w*|ctc|package|lpa)\\b"),
            Kind.EXPENSES, Pattern.compile("\\b(spend\\w*|expense\\w*|expenditure|living costs?|household)\\b"),
            Kind.SIP, Pattern.compile("\\b(sips?|invest\\w*|mutual funds?|mfs?)\\b"),
            Kind.EMI, Pattern.compile("\\b(emis?|loans?)\\b"),
            Kind.SAVINGS, Pattern.compile("\\b(savings?|saved|account|bank|corpus|lying|idle|have)\\b")));
    /** Characters between an amount and its label; anything further apart isn't linked. */
    private static final int REACH = 32;
    /** Labels written before the amount ("salary of 150k") read more reliably than ones after it. */
    private static final int AFTER_PENALTY = 2;
    /** A comma or full stop between an amount and a label usually means they belong to different phrases. */
    private static final Pattern BREAK = Pattern.compile("[,.;:!?\\n]");
    private static final int BREAK_PENALTY = 12;
    private static final Pattern AGE = Pattern.compile(
            "\\b(?:i am|i'm|im|age|aged)\\s*(?:is\\s*)?(\\d{2})\\b(?!\\s*(?:k|l|lakh|lac|%|cr))|\\b(\\d{2})\\s*(?:years?|yrs?|y)\\s*old");
    private static final Pattern YEARLY = Pattern.compile("lpa|per annum|\\bp\\.?a\\b|a year|per year|yearly|annual|ctc");
    private static final Pattern MONTHLY = Pattern.compile("month|\\bpm\\b|p\\.m|in[- ]?hand|take[- ]home");
    private static final BigDecimal YEARLY_SALARY_FROM = new BigDecimal("500000");
    private static final List<String> PLAN_WORDS = List.of("investment plan", "financial plan", "money plan", "plan to invest",
            "plan for my", "plan my", "maximum return", "max return", "best return", "invest my salary", "invest my saving",
            "where should i invest", "how should i invest", "how to invest my");
    private static final Map<String, Pattern> MENTIONS = new LinkedHashMap<>();

    static {
        MENTIONS.put("mutual funds", Pattern.compile("\\b(mfs?|mutual funds?|sips?)\\b"));
        MENTIONS.put("gold", Pattern.compile("\\bgold\\b"));
        MENTIONS.put("stocks", Pattern.compile("\\b(stocks?|shares)\\b"));
        MENTIONS.put("FDs", Pattern.compile("\\b(fds?|fixed deposits?)\\b"));
        MENTIONS.put("PPF", Pattern.compile("\\bppf\\b"));
        MENTIONS.put("NPS", Pattern.compile("\\bnps\\b"));
        MENTIONS.put("crypto", Pattern.compile("\\b(crypto\\w*|bitcoin)\\b"));
        MENTIONS.put("real estate", Pattern.compile("\\b(real estate|property|plot)\\b"));
    }

    private ProfileReader() {
    }

    public static MoneyProfile read(String question) {
        String text = question.toLowerCase(Locale.ROOT).replace('–', '-');
        Map<Kind, BigDecimal> found = new EnumMap<>(Kind.class);
        boolean salaryWasYearly = false;
        Matcher m = AMOUNT.matcher(text);
        while (m.find()) {
            BigDecimal value = value(m.group(1), m.group(2));
            if (value == null) {
                continue;
            }
            Kind kind = closestLabel(text, m.start(1), m.end());
            if (kind == null || found.containsKey(kind)) {
                continue;
            }
            if (kind == Kind.SALARY && yearly(text, m, value)) {
                value = value.divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_UP);
                salaryWasYearly = true;
            }
            found.put(kind, value);
        }

        BigDecimal salary = found.get(Kind.SALARY);
        BigDecimal savings = found.get(Kind.SAVINGS);
        boolean planWords = PLAN_WORDS.stream().anyMatch(text::contains);
        boolean asksForPlan = salary != null && (found.containsKey(Kind.EXPENSES) || savings != null || found.containsKey(Kind.SIP))
                || planWords && (salary != null || savings != null);
        List<String> mentions = new ArrayList<>();
        MENTIONS.forEach((name, pattern) -> {
            if (pattern.matcher(text).find()) {
                mentions.add(name);
            }
        });
        return new MoneyProfile(salary, salaryWasYearly, found.get(Kind.EXPENSES), found.get(Kind.SIP), found.get(Kind.EMI),
                savings, age(text), risk(text), text.matches("(?s).*\\b(max(imum)?|highest|best|high) returns?\\b.*"),
                List.copyOf(mentions), asksForPlan);
    }

    /** Rupees for a matched number and unit, or null for bare numbers too small to be money (ages, years, percents). */
    private static BigDecimal value(String digits, String unit) {
        String plain = digits.replace(",", "");
        if (plain.isEmpty()) {
            return null;
        }
        BigDecimal value = new BigDecimal(plain);
        String u = unit == null ? "" : unit;
        if (u.startsWith("cr")) {
            value = value.multiply(new BigDecimal("10000000"));
        } else if (u.startsWith("la") || u.equals("l") || u.equals("lpa")) {
            value = value.multiply(new BigDecimal("100000"));
        } else if (u.equals("k") || u.equals("thousand")) {
            value = value.multiply(new BigDecimal("1000"));
        } else if (value.compareTo(new BigDecimal("500")) < 0) {
            return null;
        }
        return value.signum() > 0 ? value.setScale(0, RoundingMode.HALF_UP) : null;
    }

    private static Kind closestLabel(String text, int start, int end) {
        Kind best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Map.Entry<Kind, Pattern> label : LABELS.entrySet()) {
            Matcher l = label.getValue().matcher(text);
            while (l.find()) {
                int distance;
                String gap;
                if (l.end() <= start) {
                    distance = start - l.end();
                    gap = text.substring(l.end(), start);
                } else if (l.start() >= end) {
                    distance = l.start() - end + AFTER_PENALTY;
                    gap = text.substring(end, l.start());
                } else {
                    continue;
                }
                if (BREAK.matcher(gap.replace("rs.", "")).find()) {
                    distance += BREAK_PENALTY;
                }
                if (distance <= REACH && distance < bestDistance) {
                    best = label.getKey();
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /** Salaries said per year, or large ones with no hint of "a month", are yearly CTC. */
    private static boolean yearly(String text, Matcher m, BigDecimal value) {
        String around = text.substring(Math.max(0, m.start() - 24), Math.min(text.length(), m.end() + 24));
        if ("lpa".equals(m.group(2)) || YEARLY.matcher(around).find()) {
            return true;
        }
        return value.compareTo(YEARLY_SALARY_FROM) >= 0 && !MONTHLY.matcher(around).find();
    }

    private static Integer age(String text) {
        Matcher m = AGE.matcher(text);
        while (m.find()) {
            int age = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
            if (age >= 18 && age <= 75) {
                return age;
            }
        }
        return null;
    }

    private static RiskLevel risk(String text) {
        if (text.matches("(?s).*\\b(low risk|no risk|safe|conservative|capital protection)\\b.*")) {
            return RiskLevel.LOW;
        }
        if (text.matches("(?s).*\\b(aggressive|high risk)\\b.*")) {
            return RiskLevel.HIGH;
        }
        if (text.matches("(?s).*\\b(moderate|medium) risk\\b.*")) {
            return RiskLevel.MODERATE;
        }
        return null;
    }
}
