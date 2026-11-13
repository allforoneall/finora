package com.mark1.tax.api;

import com.mark1.tax.advisor.Recommendation;
import com.mark1.tax.advisor.RecommendationEngine;
import com.mark1.tax.engine.TaxCalculator;
import com.mark1.tax.engine.TaxComparison;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.rules.TaxRules;
import com.mark1.tax.rules.TaxRulesCatalog;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tax")
public class TaxController {

    private final TaxRulesCatalog rules;
    private final TaxCalculator calculator;
    private final RecommendationEngine advisor;

    public TaxController(TaxRulesCatalog rules, TaxCalculator calculator, RecommendationEngine advisor) {
        this.rules = rules;
        this.calculator = calculator;
        this.advisor = advisor;
    }

    @PostMapping("/calculate")
    public TaxComparison calculate(@Valid @RequestBody TaxProfile profile) {
        return calculator.compare(profile, rules.require(profile.year()));
    }

    @PostMapping("/recommendations")
    public List<Recommendation> recommendations(@Valid @RequestBody TaxProfile profile) {
        return advisor.recommend(profile, rules.require(profile.year()));
    }

    @GetMapping("/rules/{year}")
    public TaxRules rules(@PathVariable String year) {
        return rules.require(year);
    }
}
