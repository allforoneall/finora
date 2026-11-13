package com.mark1.tax.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.engine.Money;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.invoice.InvoiceRequest;
import com.mark1.tax.privacy.ConsentPurpose;
import com.mark1.tax.privacy.ConsentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class FeedbackService {

    private final ExtractionFeedbackRepository feedback;
    private final RecommendationEventRepository events;
    private final ConsentService consents;
    private final ObjectMapper json;

    public FeedbackService(ExtractionFeedbackRepository feedback, RecommendationEventRepository events,
                           ConsentService consents, ObjectMapper json) {
        this.feedback = feedback;
        this.events = events;
        this.consents = consents;
        this.json = json;
    }

    @Transactional
    public int recordProfileReview(Long userId, String year, TaxProfile extracted, TaxProfile confirmed, String layout) {
        if (!consents.granted(userId, ConsentPurpose.PRODUCT_ANALYTICS)) {
            return 0;
        }
        Map<String, String> read = ProfileFields.flatten(json, extracted);
        Map<String, String> kept = ProfileFields.flatten(json, confirmed);
        Set<String> fields = new LinkedHashSet<>(read.keySet());
        fields.addAll(kept.keySet());
        List<ExtractionFeedback> rows = new ArrayList<>();
        for (String field : fields) {
            String before = read.get(field);
            String after = kept.get(field);
            rows.add(new ExtractionFeedback("FORM16", field, before, after, !ProfileFields.same(before, after), layout, year));
        }
        feedback.saveAll(rows);
        return rows.size();
    }

    @Transactional
    public int recordInvoiceReview(Long userId, String year, InvoiceRequest.Extracted extracted, InvoiceRequest confirmed) {
        if (extracted == null || !consents.granted(userId, ConsentPurpose.PRODUCT_ANALYTICS)) {
            return 0;
        }
        List<ExtractionFeedback> rows = List.of(
                row(year, "category", name(extracted.category()), name(confirmed.category())),
                row(year, "amount", plain(extracted.amount()), plain(confirmed.amount())),
                row(year, "gstAmount", plain(extracted.gstAmount()), plain(confirmed.gstAmount())),
                row(year, "invoiceDate", Objects.toString(extracted.invoiceDate(), null), Objects.toString(confirmed.invoiceDate(), null)));
        feedback.saveAll(rows);
        return rows.size();
    }

    @Transactional
    public boolean recordEvent(Long userId, String year, String recommendationId, RecommendationEvent.Action action, TaxProfile profile) {
        if (!consents.granted(userId, ConsentPurpose.PRODUCT_ANALYTICS)) {
            return false;
        }
        String band = profile == null ? null : incomeBand(profile.income().grossSalary());
        String age = profile == null || profile.ageGroup() == null ? null : profile.ageGroup().name();
        String regime = profile == null || profile.selectedRegime() == null ? null : profile.selectedRegime().name();
        events.save(new RecommendationEvent(recommendationId, action, year, band, age, regime));
        return true;
    }

    static String incomeBand(BigDecimal gross) {
        long lakh = Money.nz(gross).longValue() / 100_000;
        if (lakh < 5) return "UP_TO_5L";
        if (lakh < 10) return "5L_10L";
        if (lakh < 15) return "10L_15L";
        if (lakh < 25) return "15L_25L";
        if (lakh < 50) return "25L_50L";
        return "50L_PLUS";
    }

    private static ExtractionFeedback row(String year, String field, String before, String after) {
        return new ExtractionFeedback("INVOICE", field, before, after, !ProfileFields.same(before, after), null, year);
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
