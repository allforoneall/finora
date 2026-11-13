package com.mark1.tax.opportunity;

import com.mark1.tax.engine.Regime;
import com.mark1.tax.invoice.InvoiceCategory;
import com.mark1.tax.rules.TaxYearDates;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class BenefitCatalog {

    public enum Type { BUY, SELL, SPEND, FOOD, GIFT, SAVE, SALARY, NONE }

    public record Benefit(String id, Type type, String title, String section, List<Regime> regimes, String limit,
                          String conditions, String documents, InvoiceCategory invoiceCategory, String fromYear,
                          String untilYear, String source) {

        boolean appliesTo(String year) {
            if (year == null) {
                return true;
            }
            boolean afterStart = fromYear == null || !TaxYearDates.start(year).isBefore(TaxYearDates.start(fromYear));
            boolean beforeEnd = untilYear == null || !TaxYearDates.start(year).isAfter(TaxYearDates.start(untilYear));
            return afterStart && beforeEnd;
        }
    }

    private final List<Benefit> benefits;

    public BenefitCatalog() {
        this.benefits = load();
    }

    public List<Benefit> find(String year, Type type) {
        return benefits.stream()
                .filter(benefit -> benefit.appliesTo(year))
                .filter(benefit -> type == null || benefit.type() == type)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Benefit> load() {
        try (InputStream in = new ClassPathResource("tax-benefits.yaml").getInputStream()) {
            Map<String, Object> root = new Yaml().load(in);
            Map<String, String> sources = (Map<String, String>) root.get("sources");
            List<Map<String, Object>> items = (List<Map<String, Object>>) root.get("benefits");
            return items.stream().map(item -> {
                List<Regime> regimes = ((List<String>) item.getOrDefault("regimes", List.of())).stream()
                        .map(value -> Regime.valueOf(value.toUpperCase(Locale.ROOT)))
                        .toList();
                String category = (String) item.get("invoiceCategory");
                String sourceKey = (String) item.get("source");
                return new Benefit(
                        (String) item.get("id"),
                        Type.valueOf((String) item.get("type")),
                        (String) item.get("title"),
                        (String) item.get("section"),
                        regimes,
                        (String) item.get("limit"),
                        (String) item.get("conditions"),
                        (String) item.get("documents"),
                        category == null ? null : InvoiceCategory.valueOf(category),
                        (String) item.get("from"),
                        (String) item.get("until"),
                        sources.getOrDefault(sourceKey, sourceKey));
            }).toList();
        } catch (IOException exception) {
            throw new UncheckedIOException("tax-benefits.yaml could not be read.", exception);
        }
    }
}
