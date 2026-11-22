package com.mark1.tax.planner.market;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Daily mutual fund NAVs from AMFI's public NAV file, which every fund house reports to.
 * The file is fetched at most every few hours and kept in memory.
 */
@Service
public class AmfiNavService {

    public static final String SOURCE = "AMFI daily NAV (amfiindia.com)";
    private static final Logger log = LoggerFactory.getLogger(AmfiNavService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    private static final Duration MAX_AGE = Duration.ofHours(6);

    private final String url;
    private final boolean enabled;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private volatile Snapshot snapshot;

    /** The portal host directly: www.amfiindia.com only redirects there, and doesn't answer from some cloud regions. */
    public AmfiNavService(@Value("${mark1.amfi.url:https://portal.amfiindia.com/spages/NAVAll.txt}") String url,
                          @Value("${mark1.amfi.enabled:true}") boolean enabled) {
        this.url = url;
        this.enabled = enabled;
    }

    /** {@code isins}: the scheme's ISINs, usually one for growth or payout and one for reinvestment. */
    public record FundNav(String code, String name, String category, BigDecimal nav, LocalDate date, List<String> isins) {
    }

    private record Snapshot(List<FundNav> funds, Map<String, FundNav> byCode, Map<String, FundNav> byIsin, Instant fetchedAt) {
    }

    /**
     * Funds whose name contains every word of {@code query}. Names where more of the query's neighbouring words sit
     * next to each other come first, so "nifty 50" puts Nifty 50 funds above Nifty Next 50; then growth plans, then
     * shorter names.
     */
    public List<FundNav> search(String query, int limit) {
        String[] words = query == null ? new String[0] : query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        if (words.length == 0 || words[0].length() < 2) {
            return List.of();
        }
        List<Pattern> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < words.length; i++) {
            pairs.add(Pattern.compile("\\b" + Pattern.quote(words[i]) + "[\\s\\-]+" + Pattern.quote(words[i + 1])));
        }
        return current().funds().stream()
                .filter(fund -> {
                    String name = fund.name().toLowerCase(Locale.ROOT);
                    return Arrays.stream(words).allMatch(name::contains);
                })
                .sorted(Comparator
                        .comparingLong((FundNav f) -> -pairs.stream().filter(p -> p.matcher(f.name().toLowerCase(Locale.ROOT)).find()).count())
                        .thenComparing(f -> !isGrowth(f))
                        .thenComparingInt(f -> f.name().length()))
                .limit(limit)
                .toList();
    }

    public Optional<FundNav> byCode(String code) {
        return Optional.ofNullable(current().byCode().get(code));
    }

    public Optional<FundNav> byIsin(String isin) {
        return Optional.ofNullable(current().byIsin().get(isin));
    }

    private static boolean isGrowth(FundNav fund) {
        String name = fund.name().toLowerCase(Locale.ROOT);
        return name.contains("growth") && !name.contains("idcw") && !name.contains("dividend");
    }

    private Snapshot current() {
        Snapshot now = snapshot;
        if (now != null && now.fetchedAt().plus(MAX_AGE).isAfter(Instant.now())) {
            return now;
        }
        synchronized (this) {
            if (snapshot != null && snapshot.fetchedAt().plus(MAX_AGE).isAfter(Instant.now())) {
                return snapshot;
            }
            if (!enabled) {
                throw new NavUnavailableException("Live fund prices are turned off on this server.");
            }
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    throw new IOException("AMFI returned " + response.statusCode());
                }
                List<FundNav> funds = parse(response.body());
                if (funds.isEmpty()) {
                    throw new IOException("AMFI file had no funds");
                }
                Map<String, FundNav> byCode = new HashMap<>();
                Map<String, FundNav> byIsin = new HashMap<>();
                funds.forEach(fund -> {
                    byCode.put(fund.code(), fund);
                    fund.isins().forEach(isin -> byIsin.put(isin, fund));
                });
                snapshot = new Snapshot(funds, Map.copyOf(byCode), Map.copyOf(byIsin), Instant.now());
                return snapshot;
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                log.warn("Could not fetch AMFI NAVs: {}", exception.getMessage());
                if (snapshot != null) {
                    return snapshot;
                }
                throw new NavUnavailableException("Fund prices from AMFI aren't reachable right now. Try again later, or enter the price yourself.");
            }
        }
    }

    /**
     * Rows look like {@code 135762;INF846K...;-;Scheme name;Direct Plan;Growth Option;31.1190;16-Nov-2026}; older files
     * had no plan and option columns. NAV and date are always the last two fields. Category headings such as
     * {@code Open Ended Schemes(Equity Scheme - Large Cap Fund)} sit above their funds; rows without a NAV are skipped.
     */
    public static List<FundNav> parse(String text) {
        List<FundNav> funds = new ArrayList<>();
        String category = "";
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] fields = line.split(";", -1);
            if (fields.length < 6) {
                if (line.contains("Schemes(")) {
                    category = line.substring(line.indexOf('(') + 1, line.endsWith(")") ? line.length() - 1 : line.length()).trim();
                }
                continue;
            }
            String code = fields[0].trim();
            if (!code.chars().allMatch(Character::isDigit) || code.isEmpty()) {
                continue;
            }
            int last = fields.length - 1;
            try {
                BigDecimal nav = new BigDecimal(fields[last - 1].trim());
                LocalDate date = LocalDate.parse(fields[last].trim(), DATE);
                String name = Arrays.stream(fields, 3, last - 1).map(String::trim).filter(s -> !s.isEmpty() && !s.equals("-"))
                        .reduce((a, b) -> a + " - " + b).orElse("");
                List<String> isins = Arrays.stream(fields, 1, Math.min(3, last - 1)).map(String::trim)
                        .filter(s -> s.startsWith("IN") && s.length() == 12).toList();
                if (nav.signum() > 0 && !name.isEmpty()) {
                    funds.add(new FundNav(code, name, category, nav, date, isins));
                }
            } catch (NumberFormatException | DateTimeParseException ignored) {
                // "N.A." NAVs for wound-up schemes
            }
        }
        return funds;
    }

    public static class NavUnavailableException extends RuntimeException {
        public NavUnavailableException(String message) {
            super(message);
        }
    }
}
