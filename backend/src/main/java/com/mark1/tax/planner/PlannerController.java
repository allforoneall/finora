package com.mark1.tax.planner;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.planner.ai.AdvisorService;
import com.mark1.tax.planner.ai.AskAnswer;
import com.mark1.tax.planner.importer.CasParser;
import com.mark1.tax.planner.importer.CasParser.CasImport;
import com.mark1.tax.planner.invest.InvestRequest;
import com.mark1.tax.planner.invest.InvestmentPlan;
import com.mark1.tax.planner.invest.InvestmentPlanner;
import com.mark1.tax.planner.loan.FundingPlanner;
import com.mark1.tax.planner.loan.FundingReport;
import com.mark1.tax.planner.loan.FundingRequest;
import com.mark1.tax.planner.market.AmfiNavService;
import com.mark1.tax.planner.market.AmfiNavService.FundNav;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.Lot;
import com.mark1.tax.planner.portfolio.Portfolio.PriceSource;
import com.mark1.tax.planner.portfolio.PortfolioService;
import com.mark1.tax.planner.portfolio.PortfolioService.Stored;
import com.mark1.tax.planner.withdraw.WithdrawalPlan;
import com.mark1.tax.planner.withdraw.WithdrawalPlanner;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The AI Advisor: the user's portfolio and the three planners. Everything here only calculates; nothing places an
 * order, redemption, pledge or loan application.
 */
@RestController
@RequestMapping("/api/v1/me")
public class PlannerController {

    private final PortfolioService portfolios;
    private final PlannerContextFactory contexts;
    private final WithdrawalPlanner withdrawals;
    private final FundingPlanner funding;
    private final InvestmentPlanner investments;
    private final AdvisorService advisor;
    private final AmfiNavService amfi;
    private final CasParser cas;

    public PlannerController(PortfolioService portfolios, PlannerContextFactory contexts, WithdrawalPlanner withdrawals,
                             FundingPlanner funding, InvestmentPlanner investments, AdvisorService advisor, AmfiNavService amfi,
                             CasParser cas) {
        this.cas = cas;
        this.portfolios = portfolios;
        this.contexts = contexts;
        this.withdrawals = withdrawals;
        this.funding = funding;
        this.investments = investments;
        this.advisor = advisor;
        this.amfi = amfi;
    }

    /** {@code warnings}: stale prices and missing details the planners will have to assume. */
    public record PortfolioView(Portfolio portfolio, BigDecimal value, Instant updatedAt, List<String> warnings,
                                List<DataPoint> sources, String disclaimer) {
    }

    public record WithdrawRequest(@NotNull @Positive @DecimalMax("1000000000") BigDecimal amount) {
    }

    public record AskRequest(@NotBlank @Size(max = 1500) String question) {
    }

    /** {@code kind}: our best guess from AMFI's category, for the user to confirm. */
    public record FundMatch(String code, String name, String category, HoldingKind kind, BigDecimal nav, LocalDate date,
                            String source) {
    }

    public record RefreshResult(PortfolioView portfolio, int updated, List<String> notFound) {
    }

    @GetMapping("/portfolio")
    public PortfolioView portfolio(@AuthenticationPrincipal Jwt jwt) {
        Long userId = CurrentUser.id(jwt);
        return view(userId, portfolios.get(userId));
    }

    @PutMapping("/portfolio")
    public PortfolioView savePortfolio(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Portfolio body) {
        Long userId = CurrentUser.id(jwt);
        check(body);
        return view(userId, portfolios.save(userId, body));
    }

    @PostMapping("/portfolio/refresh-prices")
    public RefreshResult refreshPrices(@AuthenticationPrincipal Jwt jwt) {
        Long userId = CurrentUser.id(jwt);
        Portfolio current = portfolios.get(userId).portfolio();
        List<Holding> holdings = new ArrayList<>();
        List<String> notFound = new ArrayList<>();
        int updated = 0;
        for (Holding holding : current.holdings()) {
            if (holding.amfiCode() == null || holding.amfiCode().isBlank() || !holding.kind().mutualFund()) {
                holdings.add(holding);
                continue;
            }
            Optional<FundNav> nav = amfi.byCode(holding.amfiCode().trim());
            if (nav.isPresent()) {
                holdings.add(holding.withPrice(nav.get().nav(), nav.get().date(), PriceSource.AMFI));
                updated++;
            } else {
                holdings.add(holding);
                notFound.add(holding.name());
            }
        }
        Stored stored = updated > 0
                ? portfolios.save(userId, new Portfolio(holdings, current.finances()))
                : portfolios.get(userId);
        return new RefreshResult(view(userId, stored), updated, notFound);
    }

    /** Reads a CAS and returns the holdings found in it, for the user to review; nothing is saved here. */
    @PostMapping(value = "/portfolio/import/cas", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CasImport importCas(@RequestPart("file") MultipartFile file,
                               @RequestParam(value = "password", required = false) String password) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new PlannerInputException("Choose your CAS PDF.");
        }
        return cas.parse(file.getBytes(), password);
    }

    @GetMapping("/planner/funds")
    public List<FundMatch> funds(@RequestParam("q") String query) {
        if (query == null || query.trim().length() < 3 || query.length() > 80) {
            throw new PlannerInputException("Type at least 3 letters of the fund's name.");
        }
        return amfi.search(query, 20).stream()
                .map(f -> new FundMatch(f.code(), f.name(), f.category(), guessKind(f), f.nav(), f.date(), AmfiNavService.SOURCE))
                .toList();
    }

    @PostMapping("/planner/withdraw")
    public WithdrawalPlan withdraw(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody WithdrawRequest body) {
        PlannerContext ctx = contexts.forUser(CurrentUser.id(jwt));
        if (ctx.portfolio().holdings().isEmpty()) {
            throw new PlannerInputException("Add your investments under Portfolio first.");
        }
        return withdrawals.plan(ctx, body.amount());
    }

    @PostMapping("/planner/invest")
    public InvestmentPlan invest(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InvestRequest body) {
        return investments.plan(contexts.forUser(CurrentUser.id(jwt)), body);
    }

    @PostMapping("/planner/fund")
    public FundingReport fund(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FundingRequest body) {
        return funding.plan(contexts.forUser(CurrentUser.id(jwt)), body);
    }

    @PostMapping("/planner/ask")
    public AskAnswer ask(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AskRequest body) {
        return advisor.ask(CurrentUser.id(jwt), body.question().trim());
    }

    private PortfolioView view(Long userId, Stored stored) {
        PlannerContext ctx = contexts.build(stored.portfolio(), userId);
        return new PortfolioView(stored.portfolio(), stored.portfolio().value(), stored.updatedAt(), ctx.warnings(),
                ctx.sources(), Disclosures.GENERAL);
    }

    private static void check(Portfolio portfolio) {
        Set<String> ids = new HashSet<>();
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (Holding holding : portfolio.holdings()) {
            if (!ids.add(holding.id())) {
                throw new PlannerInputException("Two holdings share the id " + holding.id() + ".");
            }
            for (Lot lot : holding.lots()) {
                if (lot.date().isAfter(tomorrow)) {
                    throw new PlannerInputException(holding.name() + ": a purchase date is in the future.");
                }
                if (lot.date().isBefore(LocalDate.of(1980, 1, 1))) {
                    throw new PlannerInputException(holding.name() + ": a purchase date is before 1980.");
                }
            }
        }
    }

    public static HoldingKind guessKind(FundNav fund) {
        String category = fund.category().toLowerCase(Locale.ROOT);
        String name = fund.name().toLowerCase(Locale.ROOT);
        boolean fundOfFunds = name.contains("fof") || name.contains("fund of fund") || category.contains("fof");
        if (category.contains("gold") || name.contains("gold")) {
            return name.contains("etf") && !fundOfFunds ? HoldingKind.GOLD_ETF : HoldingKind.OTHER_FUND;
        }
        if (category.contains("debt scheme") || category.contains("income")) {
            return HoldingKind.DEBT_FUND;
        }
        if (category.contains("equity scheme") || category.contains("elss") || category.contains("aggressive hybrid")
                || category.contains("arbitrage") || category.contains("equity savings")) {
            return name.contains("etf") ? HoldingKind.EQUITY_ETF : HoldingKind.EQUITY_FUND;
        }
        if (name.contains("nifty") || name.contains("sensex") || name.contains("bse ")) {
            return name.contains("etf") ? HoldingKind.EQUITY_ETF : HoldingKind.EQUITY_FUND;
        }
        return HoldingKind.OTHER_FUND;
    }

    public static class PlannerInputException extends RuntimeException {
        public PlannerInputException(String message) {
            super(message);
        }
    }
}
