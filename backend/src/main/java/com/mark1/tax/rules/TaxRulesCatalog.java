package com.mark1.tax.rules;

import com.mark1.tax.engine.AgeGroup;
import com.mark1.tax.engine.Allowances;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class TaxRulesCatalog {

    private final Map<String, TaxRules> byId;

    public TaxRulesCatalog() {
        this.byId = load();
    }

    public TaxRules require(String year) {
        TaxRules rules = byId.get(year);
        if (rules == null) {
            throw new UnknownTaxYearException(year);
        }
        return rules;
    }

    public Map<String, TaxRules> all() {
        return byId;
    }

    private static Map<String, TaxRules> load() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath:tax-rules/*.yaml");
            Map<String, TaxRules> loaded = new LinkedHashMap<>();
            Yaml yaml = new Yaml();
            for (Resource resource : resources) {
                try (InputStream in = resource.getInputStream()) {
                    Map<String, Object> root = yaml.load(in);
                    TaxRules rules = map(root);
                    loaded.put(rules.id(), rules);
                }
            }
            if (loaded.isEmpty()) {
                throw new IllegalStateException("No tax rule files were found.");
            }
            return Map.copyOf(loaded);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read tax rules.", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static TaxRules map(Map<String, Object> root) {
        Map<String, Object> standard = map(root, "standardDeduction");
        Map<String, Object> nps = map(root, "employerNpsPercent");
        Map<String, Object> rebate = map(root, "rebate");
        Map<String, Object> slabs = map(root, "slabs");
        Map<String, Object> old = map(slabs, "old");
        Map<String, Object> surcharge = map(root, "surcharge");
        Map<String, Object> limits = map(root, "limits");
        return new TaxRules(
                text(root, "id"),
                text(root, "displayName"),
                text(root, "assessmentYear"),
                text(root, "act"),
                integer(root.get("cessPercent")),
                money(standard.get("old")),
                money(standard.get("new")),
                integer(nps.get("old")),
                integer(nps.get("new")),
                integer(nps.get("government")),
                money(root.get("employerContributionCap")),
                rebate(map(rebate, "old")),
                rebate(map(rebate, "new")),
                slabs((List<Map<String, Object>>) slabs.get("new")),
                Map.of(
                        AgeGroup.BELOW_60, slabs((List<Map<String, Object>>) old.get("below60")),
                        AgeGroup.SENIOR, slabs((List<Map<String, Object>>) old.get("senior")),
                        AgeGroup.SUPER_SENIOR, slabs((List<Map<String, Object>>) old.get("superSenior"))
                ),
                bands((List<Map<String, Object>>) surcharge.get("new")),
                bands((List<Map<String, Object>>) surcharge.get("old")),
                new TaxRules.Limits(
                        money(limits.get("section80cCombined")),
                        money(limits.get("section80ccd1b")),
                        money(limits.get("section80dSelf")),
                        money(limits.get("section80dSelfSenior")),
                        money(limits.get("section80dParents")),
                        money(limits.get("section80dParentsSenior")),
                        money(limits.get("section80dMax")),
                        money(limits.get("section80tta")),
                        money(limits.get("section80ttb")),
                        money(limits.get("housePropertyLossSetOff")),
                        money(limits.get("selfOccupiedInterest")),
                        money(limits.get("familyPension")),
                        money(limits.get("preventiveCheckup")),
                        money(limits.get("donationCashLimit")),
                        integer(limits.get("donationQualifyingPercent")),
                        money(limits.get("evLoanInterest")),
                        money(limits.get("specifiedDisease")),
                        money(limits.get("specifiedDiseaseSenior")),
                        money(limits.get("rentWithoutHraMonthly")),
                        money(limits.get("disability")),
                        money(limits.get("severeDisability")),
                        money(limits.get("repairLoanInterest")),
                        money(limits.get("firstHomeLoanInterest")),
                        money(limits.get("affordableHomeLoanInterest"))
                ),
                allowances(map(root, "allowances")),
                List.copyOf((List<String>) root.get("hraMetroCities")),
                labels(root.get("sectionLabels"))
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> root, String key) {
        return (Map<String, Object>) root.get(key);
    }

    private static TaxRules.AllowanceLimits allowances(Map<String, Object> values) {
        return new TaxRules.AllowanceLimits(
                money(values.get("childEducationMonthly")),
                money(values.get("childHostelMonthly")),
                integer(values.get("maxChildren")),
                money(values.get("disabledTransportMonthly")),
                money(values.get("disabledTransportMonthlyMetro")),
                integer(values.get("transportSystemPercent")),
                money(values.get("transportSystemMonthly")),
                money(values.get("mealPerMeal")),
                money(values.get("giftNilBelow")),
                areas(values.get("areaMonthly"), TaxRulesCatalog::money),
                areas(values.get("areaPercentOfBasic"), TaxRulesCatalog::integer));
    }

    @SuppressWarnings("unchecked")
    private static <T> Map<Allowances.AreaKind, T> areas(Object value, java.util.function.Function<Object, T> parse) {
        Map<Allowances.AreaKind, T> areas = new EnumMap<>(Allowances.AreaKind.class);
        if (value != null) {
            ((Map<String, Object>) value).forEach((key, item) -> areas.put(Allowances.AreaKind.valueOf(key), parse.apply(item)));
        }
        return Map.copyOf(areas);
    }

    private static TaxRules.Rebate rebate(Map<String, Object> values) {
        return new TaxRules.Rebate(money(values.get("incomeLimit")), money(values.get("maxAmount")));
    }

    private static List<TaxRules.Slab> slabs(List<Map<String, Object>> values) {
        return values.stream()
                .map(slab -> new TaxRules.Slab(slab.get("upTo") == null ? null : money(slab.get("upTo")), integer(slab.get("percent"))))
                .toList();
    }

    private static List<TaxRules.SurchargeBand> bands(List<Map<String, Object>> values) {
        return values.stream()
                .map(band -> new TaxRules.SurchargeBand(
                        money(band.get("above")),
                        band.get("upTo") == null ? null : money(band.get("upTo")),
                        integer(band.get("percent"))))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> labels(Object value) {
        Map<String, Object> raw = (Map<String, Object>) value;
        Map<String, String> labels = new LinkedHashMap<>();
        raw.forEach((key, item) -> labels.put(key, item.toString()));
        return Map.copyOf(labels);
    }

    private static String text(Map<String, Object> root, String key) {
        return root.get(key).toString();
    }

    private static int integer(Object value) {
        return Integer.parseInt(value.toString());
    }

    private static BigDecimal money(Object value) {
        return new BigDecimal(value.toString());
    }
}
