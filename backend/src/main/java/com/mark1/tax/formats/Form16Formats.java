package com.mark1.tax.formats;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.form16.Captions;
import com.mark1.tax.form16.ExtractedForm16;
import com.mark1.tax.form16.Form16Case;
import com.mark1.tax.form16.FormatSource;
import com.mark1.tax.form16.LearnedFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records how each upload was classified and turns recurring Case 3 layouts into learned formats.
 * A Case 3 upload can be learned only when its key figures were printed and every Part B check passed, so a
 * format never encodes a caption that led to a wrong figure.
 */
@Service
public class Form16Formats implements FormatSource {

    private static final Logger log = LoggerFactory.getLogger(Form16Formats.class);
    /** Totals that pin down a layout; at least {@link #MIN_KEY_CAPTIONS} of them must have captions to learn it. */
    private static final Set<String> KEY_FIGURES = Set.of("salary", "incomeFromSalary", "grossTotalIncome", "taxable", "taxPayable");
    private static final int MIN_KEY_CAPTIONS = 3;
    private static final TypeReference<Map<String, String>> CAPTIONS = new TypeReference<>() {
    };

    private final Form16FormatRepository formats;
    private final UploadedForm16Repository uploads;
    private final ObjectMapper json;
    private final int minSamples;
    private volatile List<LearnedFormat> cache;

    public Form16Formats(Form16FormatRepository formats, UploadedForm16Repository uploads, ObjectMapper json,
                         @Value("${mark1.form16.learn-min-samples:1}") int minSamples) {
        this.formats = formats;
        this.uploads = uploads;
        this.json = json;
        this.minSamples = Math.max(1, minSamples);
    }

    @Override
    public List<LearnedFormat> active() {
        List<LearnedFormat> current = cache;
        if (current == null) {
            current = load();
        }
        return current;
    }

    /** Never fails the upload: a database error is logged and the classification is skipped. */
    public void record(Long userId, String year, ExtractedForm16 form) {
        try {
            Map<String, String> captions = form.captions();
            boolean learnable = Form16Case.CASE_3.equals(form.formatCase()) && learnable(form);
            String signature = captions.isEmpty() ? null : Captions.signature(captions);
            Long formatId = null;
            if (ExtractedForm16.LAYOUT_LEARNED.equals(form.layout())) {
                Form16Format format = formats.findAll().stream()
                        .filter(f -> Form16Case.of(f.getCaseNumber()).equals(form.formatCase())).findFirst().orElse(null);
                if (format != null) {
                    format.addSamples(1);
                    formats.save(format);
                    formatId = format.getId();
                }
            }
            uploads.save(new UploadedForm16(userId, year, form.formatCase(), formatId, form.layout(), form.readStatus(),
                    signature, captions.isEmpty() ? null : write(captions), learnable));
        } catch (DataAccessException exception) {
            log.warn("Could not record how the Form 16 was classified: {}", exception.getMessage());
        }
    }

    /**
     * Groups learnable Case 3 uploads by the captions their figures were printed under. A group whose layout is
     * already known joins that format; a new group with enough uploads becomes the next case number.
     */
    @Transactional
    public LearnReport learn() {
        Map<String, List<UploadedForm16>> groups = new LinkedHashMap<>();
        for (UploadedForm16 upload : uploads.findByFormatCaseAndLearnableTrue(Form16Case.CASE_3)) {
            if (upload.getSignature() != null) {
                groups.computeIfAbsent(upload.getSignature(), key -> new ArrayList<>()).add(upload);
            }
        }
        List<String> created = new ArrayList<>();
        int reclassified = 0;
        int waiting = 0;
        int next = Math.max(Form16Case.FIRST_LEARNED - 1, formats.maxCaseNumber()) + 1;
        for (Map.Entry<String, List<UploadedForm16>> group : groups.entrySet()) {
            List<UploadedForm16> members = group.getValue();
            Form16Format format = formats.findBySignature(group.getKey()).orElse(null);
            if (format == null) {
                if (members.size() < minSamples) {
                    waiting += members.size();
                    continue;
                }
                format = formats.save(new Form16Format(next++, group.getKey(), members.getFirst().getCaptionsJson()));
                created.add(Form16Case.of(format.getCaseNumber()));
            }
            format.addSamples(members.size());
            for (UploadedForm16 upload : members) {
                upload.reclassify(format);
            }
            reclassified += members.size();
        }
        cache = null;
        if (!created.isEmpty() || reclassified > 0) {
            log.info("Form 16 formats learned: {} new ({}), {} Case 3 uploads reclassified, {} waiting for more samples.",
                    created.size(), String.join(", ", created), reclassified, waiting);
        }
        return new LearnReport(created, reclassified, waiting);
    }

    public List<FormatView> list() {
        return formats.findAllByOrderByCaseNumberAsc().stream()
                .map(f -> new FormatView(Form16Case.of(f.getCaseNumber()), f.getSampleCount(), read(f.getCaptionsJson()),
                        f.getCreatedAt(), f.getUpdatedAt()))
                .toList();
    }

    public Map<String, Long> countsByCase() {
        Map<String, Long> counts = new LinkedHashMap<>();
        uploads.countByCase().forEach(c -> counts.put(c.getFormatCase(), c.getUploads()));
        return counts;
    }

    private static boolean learnable(ExtractedForm16 form) {
        boolean checksPassed = form.checks().stream().allMatch(check -> check.passed());
        long keyCaptions = form.captions().keySet().stream().filter(KEY_FIGURES::contains).count();
        return checksPassed && keyCaptions >= MIN_KEY_CAPTIONS;
    }

    private synchronized List<LearnedFormat> load() {
        if (cache != null) {
            return cache;
        }
        try {
            cache = formats.findAllByOrderByCaseNumberAsc().stream()
                    .map(f -> new LearnedFormat(f.getCaseNumber(), read(f.getCaptionsJson())))
                    .toList();
        } catch (DataAccessException exception) {
            log.warn("Learned Form 16 formats could not be loaded: {}", exception.getMessage());
            return List.of();
        }
        return cache;
    }

    private String write(Map<String, String> captions) {
        try {
            return json.writeValueAsString(captions);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, String> read(String captions) {
        try {
            return json.readValue(captions, CAPTIONS);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("A stored Form 16 format could not be read.", exception);
        }
    }

    public record LearnReport(List<String> newFormats, int reclassifiedUploads, int waitingForMoreSamples) {
    }

    public record FormatView(String formatCase, int uploads, Map<String, String> captions,
                             java.time.Instant learnedAt, java.time.Instant lastSeenAt) {
    }
}
