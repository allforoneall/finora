package com.mark1.tax.opportunity;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class OpportunityController {

    private final OpportunityService opportunities;
    private final BenefitCatalog benefits;
    private final TaxRulesCatalog rules;

    public OpportunityController(OpportunityService opportunities, BenefitCatalog benefits, TaxRulesCatalog rules) {
        this.opportunities = opportunities;
        this.benefits = benefits;
        this.rules = rules;
    }

    @GetMapping("/api/v1/me/years/{year}/opportunities")
    public OpportunityService.OpportunityReport report(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return opportunities.report(CurrentUser.id(jwt), year);
    }

    @GetMapping("/api/v1/tax/benefits")
    public List<BenefitCatalog.Benefit> benefits(@RequestParam(required = false) String year,
                                                 @RequestParam(required = false) BenefitCatalog.Type type) {
        if (year != null) {
            rules.require(year);
        }
        return benefits.find(year, type);
    }
}
