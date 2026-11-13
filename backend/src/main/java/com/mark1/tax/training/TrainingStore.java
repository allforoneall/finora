package com.mark1.tax.training;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mark1.tax.analytics.ProfileFields;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.form16.ExtractedForm16;
import com.mark1.tax.form16.Form16Parser;
import com.mark1.tax.privacy.ConsentPurpose;
import com.mark1.tax.privacy.ConsentService;
import com.mark1.tax.privacy.UserKeyService;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

@Service
public class TrainingStore {

    private static final Logger log = LoggerFactory.getLogger(TrainingStore.class);
    private static final int MAX_MISMATCHES = 200;
    /** Keeps each MongoDB document under its 16 MB limit after encryption and base64. */
    private static final int MAX_PDF_BYTES = 10 * 1024 * 1024;
    private static final List<String> IDENTITY_FIELDS = List.of(
            "employerName", "employerTan", "employerPan", "employeeName", "employeePan", "maskedPan", "certificateNumber");

    private final Form16TrainingRepository documents;
    private final TrainingIndexes indexes;
    private final ConsentService consents;
    private final UserKeyService keys;
    private final Form16Parser parser;
    private final ObjectMapper json;
    private final Duration retention;

    public TrainingStore(Form16TrainingRepository documents, TrainingIndexes indexes, ConsentService consents,
                         UserKeyService keys, Form16Parser parser, ObjectMapper json,
                         @Value("${mark1.training.retention:365d}") Duration retention) {
        this.documents = documents;
        this.indexes = indexes;
        this.consents = consents;
        this.keys = keys;
        this.parser = parser;
        this.json = json;
        this.retention = retention;
    }

    /**
     * Keeps an encrypted copy of the PDF and the full parser output, only with the user's consent.
     * A MongoDB failure is logged and reported as "not stored" so the upload itself still succeeds.
     */
    public Optional<DocumentView> storeIfConsented(Long userId, String year, byte[] pdf, String password,
                                                   ExtractedForm16 form, String layout) {
        if (!consents.granted(userId, ConsentPurpose.FORM16_TRAINING)) {
            return Optional.empty();
        }
        if (!indexes.ensure()) {
            return Optional.empty();
        }
        byte[] unlocked = parser.unlock(pdf, password);
        if (unlocked.length > MAX_PDF_BYTES) {
            log.warn("Form 16 of {} bytes is too large to keep for training.", unlocked.length);
            return Optional.empty();
        }
        ObjectNode extracted = json.valueToTree(form);
        ObjectNode identity = json.createObjectNode();
        for (String field : IDENTITY_FIELDS) {
            JsonNode value = extracted.remove(field);
            if (value != null) {
                identity.set(field, value);
            }
        }
        try {
            Form16Training document = documents.findByUserIdAndTaxYear(userId, year)
                    .orElseGet(() -> new Form16Training(userId, year));
            document.replace(keys.encrypt(userId, unlocked), unlocked.length, layout, Document.parse(extracted.toString()),
                    keys.encrypt(userId, identity.toString().getBytes(StandardCharsets.UTF_8)), Instant.now().plus(retention));
            return Optional.of(DocumentView.of(documents.save(document)));
        } catch (DataAccessException exception) {
            log.warn("Could not keep the Form 16 for training because MongoDB is unavailable: {}", exception.getMessage());
            return Optional.empty();
        }
    }

    /** Records what the user finally saved, which is the answer the parser is scored against. */
    public void recordConfirmed(Long userId, String year, TaxProfile profile) {
        try {
            documents.findByUserIdAndTaxYear(userId, year).ifPresent(document -> {
                document.confirm(Document.parse(write(profile)));
                documents.save(document);
            });
        } catch (DataAccessException exception) {
            log.warn("Could not record the confirmed profile in MongoDB: {}", exception.getMessage());
        }
    }

    public List<DocumentView> list(Long userId) {
        return documents.findByUserIdOrderByTaxYearAsc(userId).stream().map(DocumentView::of).toList();
    }

    public void delete(Long userId, String id) {
        documents.delete(documents.findByIdAndUserId(id, userId).orElseThrow(() -> new DocumentNotFoundException(id)));
    }

    public List<AdminDocumentView> all() {
        return documents.findAll().stream().map(AdminDocumentView::of).toList();
    }

    public byte[] pdf(String id) {
        Form16Training document = require(id);
        return keys.decrypt(document.getUserId(), document.getEncryptedPdf());
    }

    /** The complete parser output with identity fields decrypted, plus the confirmed profile. */
    public TrainingRecord record(String id) {
        Form16Training document = require(id);
        ObjectNode extracted = (ObjectNode) read(document.getExtracted());
        if (document.getEncryptedIdentity() != null) {
            extracted.setAll((ObjectNode) read(new String(keys.decrypt(document.getUserId(), document.getEncryptedIdentity()), StandardCharsets.UTF_8)));
        }
        return new TrainingRecord(document.getId(), document.getUserId(), document.getTaxYear(), document.getLayout(),
                document.getSizeBytes(), document.getCreatedAt(), document.getExpiresAt(), extracted,
                document.getConfirmed() == null ? null : read(document.getConfirmed()), document.getConfirmedAt());
    }

    public Evaluation evaluate() {
        Map<String, int[]> perField = new TreeMap<>();
        Map<String, int[]> perLayout = new TreeMap<>();
        List<Mismatch> mismatches = new ArrayList<>();
        int evaluated = 0;
        int failed = 0;
        int unconfirmed = 0;
        for (Form16Training document : documents.findAll()) {
            if (document.getConfirmed() == null) {
                unconfirmed++;
                continue;
            }
            TaxProfile parsed;
            try {
                parsed = parser.parse(keys.decrypt(document.getUserId(), document.getEncryptedPdf()), null).suggestedProfile();
            } catch (RuntimeException exception) {
                failed++;
                perLayout.computeIfAbsent(String.valueOf(document.getLayout()), k -> new int[2])[0]++;
                continue;
            }
            evaluated++;
            Map<String, String> got = ProfileFields.flatten(json, parsed);
            Map<String, String> want = ProfileFields.flatten(json, json.convertValue(read(document.getConfirmed()), TaxProfile.class));
            Set<String> fields = new LinkedHashSet<>(got.keySet());
            fields.addAll(want.keySet());
            boolean allRight = true;
            for (String field : fields) {
                boolean right = ProfileFields.same(got.get(field), want.get(field));
                int[] counts = perField.computeIfAbsent(field, k -> new int[2]);
                counts[0]++;
                if (right) {
                    counts[1]++;
                } else {
                    allRight = false;
                    if (mismatches.size() < MAX_MISMATCHES) {
                        mismatches.add(new Mismatch(document.getId(), document.getLayout(), field, got.get(field), want.get(field)));
                    }
                }
            }
            int[] layout = perLayout.computeIfAbsent(String.valueOf(document.getLayout()), k -> new int[2]);
            layout[0]++;
            if (allRight) {
                layout[1]++;
            }
        }
        List<FieldScore> fieldScores = perField.entrySet().stream()
                .map(e -> new FieldScore(e.getKey(), e.getValue()[0], e.getValue()[1], percent(e.getValue()[1], e.getValue()[0])))
                .toList();
        List<LayoutScore> layoutScores = perLayout.entrySet().stream()
                .map(e -> new LayoutScore(e.getKey(), e.getValue()[0], e.getValue()[1], percent(e.getValue()[1], e.getValue()[0])))
                .toList();
        return new Evaluation(evaluated, failed, unconfirmed, fieldScores, layoutScores, mismatches);
    }

    private Form16Training require(String id) {
        return documents.findById(id).orElseThrow(() -> new DocumentNotFoundException(id));
    }

    private static double percent(int part, int whole) {
        return whole == 0 ? 0 : Math.round(1000.0 * part / whole) / 10.0;
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not store the training data.", exception);
        }
    }

    private JsonNode read(Document document) {
        return read(document.toJson());
    }

    private JsonNode read(String value) {
        try {
            return json.readTree(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored training data could not be read.", exception);
        }
    }

    public record DocumentView(String id, String year, int sizeBytes, String layout, Instant storedAt, Instant deleteAfter,
                               boolean confirmed) {
        static DocumentView of(Form16Training d) {
            return new DocumentView(d.getId(), d.getTaxYear(), d.getSizeBytes(), d.getLayout(), d.getCreatedAt(),
                    d.getExpiresAt(), d.getConfirmed() != null);
        }
    }

    public record AdminDocumentView(String id, Long userId, String year, int sizeBytes, String layout, Instant storedAt,
                                    Instant deleteAfter, boolean confirmed) {
        static AdminDocumentView of(Form16Training d) {
            return new AdminDocumentView(d.getId(), d.getUserId(), d.getTaxYear(), d.getSizeBytes(), d.getLayout(),
                    d.getCreatedAt(), d.getExpiresAt(), d.getConfirmed() != null);
        }
    }

    public record TrainingRecord(String id, Long userId, String year, String layout, int sizeBytes, Instant storedAt,
                                 Instant deleteAfter, JsonNode extracted, JsonNode confirmed, Instant confirmedAt) {
    }

    public record Evaluation(int documentsEvaluated, int documentsFailedToParse, int documentsWithoutConfirmedProfile,
                             List<FieldScore> fields, List<LayoutScore> layouts, List<Mismatch> mismatches) {
    }

    public record FieldScore(String field, int compared, int correct, double accuracyPercent) {
    }

    public record LayoutScore(String layout, int documents, int fullyCorrect, double accuracyPercent) {
    }

    public record Mismatch(String documentId, String layout, String field, String parsed, String confirmed) {
    }

    public static class DocumentNotFoundException extends RuntimeException {
        public DocumentNotFoundException(String id) {
            super("Stored Form 16 " + id + " not found.");
        }
    }
}
