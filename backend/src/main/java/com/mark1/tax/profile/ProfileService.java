package com.mark1.tax.profile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.analytics.FeedbackService;
import com.mark1.tax.engine.Allowances;
import com.mark1.tax.engine.ReturnFacts;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.rules.TaxRulesCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class ProfileService {

    private final SavedProfileRepository profiles;
    private final TaxRulesCatalog rules;
    private final ObjectMapper json;
    private final FeedbackService feedback;

    public ProfileService(SavedProfileRepository profiles, TaxRulesCatalog rules, ObjectMapper json, FeedbackService feedback) {
        this.profiles = profiles;
        this.rules = rules;
        this.json = json;
        this.feedback = feedback;
    }

    @Transactional
    public ProfileView saveManual(Long userId, String year, TaxProfile profile) {
        rules.require(year);
        TaxProfile forYear = forYear(year, profile);
        SavedProfile saved = profiles.findByUserIdAndTaxYear(userId, year)
                .orElseGet(() -> new SavedProfile(userId, year));
        if (saved.getExtractedJson() != null) {
            feedback.recordProfileReview(userId, year, read(saved.getExtractedJson()), forYear, saved.getLayout());
        }
        saved.update(write(forYear), "MANUAL", null, null);
        saved.reviewed();
        return view(profiles.save(saved));
    }

    @Transactional
    /** {@code salaryRead} is false for a Form 16 with only Part A, whose TDS is added to the salary already entered. */
    public ProfileView saveFromForm16(Long userId, String year, TaxProfile extracted, boolean salaryRead,
                                      String maskedPan, String employer, String layout) {
        rules.require(year);
        SavedProfile saved = profiles.findByUserIdAndTaxYear(userId, year)
                .orElseGet(() -> new SavedProfile(userId, year));
        TaxProfile forYear = forYear(year, saved.getProfileJson() == null ? extracted
                : keepAnswers(extracted, read(saved.getProfileJson()), salaryRead));
        String value = write(forYear);
        saved.update(value, "FORM16", maskedPan, employer);
        saved.extracted(value, layout);
        return view(profiles.save(saved));
    }

    /** Records whether the user lives in a 50% HRA city, if the year has a profile. */
    @Transactional
    public void setMetro(Long userId, String year, boolean metro) {
        profiles.findByUserIdAndTaxYear(userId, year).ifPresent(saved -> {
            TaxProfile profile = read(saved.getProfileJson());
            if (!Boolean.valueOf(metro).equals(profile.metro())) {
                saved.update(write(profile.withMetro(metro)), saved.getSource(), null, null);
                profiles.save(saved);
            }
        });
    }

    /** Saves the answers that decide the ITR form. The year must already have a profile. */
    @Transactional
    public ProfileView setReturnFacts(Long userId, String year, ReturnFacts facts) {
        SavedProfile saved = profiles.findByUserIdAndTaxYear(userId, year)
                .orElseThrow(() -> new ProfileNotFoundException(year));
        TaxProfile profile = read(saved.getProfileJson()).withReturnFacts(facts);
        saved.update(write(profile), saved.getSource(), null, null);
        return view(profiles.save(saved));
    }

    /** Saves the itemised salary allowances. The year must already have a profile. */
    @Transactional
    public ProfileView setAllowances(Long userId, String year, Allowances allowances) {
        SavedProfile saved = profiles.findByUserIdAndTaxYear(userId, year)
                .orElseThrow(() -> new ProfileNotFoundException(year));
        TaxProfile profile = read(saved.getProfileJson()).withAllowances(allowances);
        saved.update(write(profile), saved.getSource(), null, null);
        return view(profiles.save(saved));
    }

    @Transactional(readOnly = true)
    public ProfileView get(Long userId, String year) {
        return find(userId, year).orElseThrow(() -> new ProfileNotFoundException(year));
    }

    @Transactional(readOnly = true)
    public Optional<ProfileView> find(Long userId, String year) {
        return profiles.findByUserIdAndTaxYear(userId, year).map(this::view);
    }

    @Transactional(readOnly = true)
    public List<ProfileView> all(Long userId) {
        return profiles.findByUserIdOrderByTaxYearAsc(userId).stream().map(this::view).toList();
    }

    /** Answers a Form 16 can't contain survive a new upload. */
    private static TaxProfile keepAnswers(TaxProfile extracted, TaxProfile previous, boolean salaryRead) {
        TaxProfile figures = salaryRead ? extracted : previous;
        return new TaxProfile(extracted.year(), figures.ageGroup(), extracted.resident(),
                extracted.metro() == null ? previous.metro() : extracted.metro(),
                figures.selectedRegime(), figures.income(), figures.deductions(),
                extracted.tds() == null ? previous.tds() : extracted.tds(),
                figures.formDeclaredTax(),
                extracted.governmentEmployer() == null ? previous.governmentEmployer() : extracted.governmentEmployer(),
                previous.disability(), previous.returnFacts(), previous.allowances());
    }

    private static TaxProfile forYear(String year, TaxProfile profile) {
        return new TaxProfile(year, profile.ageGroup(), profile.resident(), profile.metro(),
                profile.selectedRegime(), profile.income(), profile.deductions(), profile.tds(), profile.formDeclaredTax(),
                profile.governmentEmployer(), profile.disability(), profile.returnFacts(), profile.allowances());
    }

    private ProfileView view(SavedProfile saved) {
        return new ProfileView(saved.getTaxYear(), read(saved.getProfileJson()), saved.getSource(),
                saved.getMaskedPan(), saved.getEmployer(), saved.getUpdatedAt());
    }

    private String write(TaxProfile profile) {
        try {
            return json.writeValueAsString(profile);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not store the tax profile.", exception);
        }
    }

    private TaxProfile read(String value) {
        try {
            return json.readValue(value, TaxProfile.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored tax profile could not be read.", exception);
        }
    }

    public record ProfileView(String year, TaxProfile profile, String source, String maskedPan, String employer, Instant updatedAt) {
    }

    public static class ProfileNotFoundException extends RuntimeException {
        public ProfileNotFoundException(String year) {
            super("No tax profile for " + year + ". Upload a Form 16 or save a profile first.");
        }
    }
}
