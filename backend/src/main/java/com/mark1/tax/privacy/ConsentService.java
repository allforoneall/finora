package com.mark1.tax.privacy;

import com.mark1.tax.training.Form16TrainingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ConsentService {

    public static final String POLICY_VERSION = "2026-10";

    private final ConsentRepository consents;
    private final Form16TrainingRepository documents;

    public ConsentService(ConsentRepository consents, Form16TrainingRepository documents) {
        this.consents = consents;
        this.documents = documents;
    }

    @Transactional(readOnly = true)
    public boolean granted(Long userId, ConsentPurpose purpose) {
        return consents.findByUserIdAndPurpose(userId, purpose).map(Consent::isGranted).orElse(false);
    }

    @Transactional(readOnly = true)
    public List<ConsentView> list(Long userId) {
        Map<ConsentPurpose, Consent> saved = consents.findByUserId(userId).stream()
                .collect(Collectors.toMap(Consent::getPurpose, Function.identity()));
        return Arrays.stream(ConsentPurpose.values())
                .map(purpose -> ConsentView.of(purpose, saved.get(purpose)))
                .toList();
    }

    @Transactional
    public ConsentView set(Long userId, ConsentPurpose purpose, boolean granted) {
        Consent consent = consents.findByUserIdAndPurpose(userId, purpose)
                .orElseGet(() -> new Consent(userId, purpose));
        consent.set(granted, POLICY_VERSION);
        consents.save(consent);
        if (!granted && purpose == ConsentPurpose.FORM16_TRAINING) {
            documents.deleteByUserId(userId);
        }
        return ConsentView.of(purpose, consent);
    }

    public record ConsentView(ConsentPurpose purpose, String description, boolean granted, String policyVersion, Instant updatedAt) {
        static ConsentView of(ConsentPurpose purpose, Consent consent) {
            return consent == null
                    ? new ConsentView(purpose, purpose.description(), false, null, null)
                    : new ConsentView(purpose, purpose.description(), consent.isGranted(), consent.getPolicyVersion(), consent.getUpdatedAt());
        }
    }
}
