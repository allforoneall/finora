package com.mark1.tax.invoice;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.analytics.FeedbackService;
import com.mark1.tax.form16.Form16ParseException;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.TaxRulesCatalog;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
public class InvoiceController {

    private final InvoiceRepository invoices;
    private final InvoiceExtractor extractor;
    private final SavingsService savings;
    private final TaxRulesCatalog rules;
    private final FeedbackService feedback;
    private final ProfileService profiles;

    public InvoiceController(InvoiceRepository invoices, InvoiceExtractor extractor, SavingsService savings,
                             TaxRulesCatalog rules, FeedbackService feedback, ProfileService profiles) {
        this.invoices = invoices;
        this.extractor = extractor;
        this.savings = savings;
        this.rules = rules;
        this.feedback = feedback;
        this.profiles = profiles;
    }

    @PostMapping(value = "/api/v1/me/invoices/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InvoiceDraft extract(@RequestPart("file") MultipartFile file,
                                @RequestParam(value = "password", required = false) String password) {
        try {
            return extractor.extract(file.getBytes(), password);
        } catch (IOException exception) {
            throw new Form16ParseException("The PDF could not be read.");
        }
    }

    @PostMapping("/api/v1/me/years/{year}/invoices")
    public ResponseEntity<InvoiceView> create(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                              @Valid @RequestBody InvoiceRequest request) {
        rules.require(year);
        Long userId = CurrentUser.id(jwt);
        Invoice saved = invoices.save(new Invoice(userId, year, request));
        if (request.category() == InvoiceCategory.RENT && request.rentMetro() != null) {
            profiles.setMetro(userId, year, request.rentMetro());
        }
        feedback.recordInvoiceReview(userId, year, request.extracted(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(InvoiceView.of(saved));
    }

    /** Which section the bill falls under, in which regime, and how much tax it would save. Nothing is saved. */
    @PostMapping("/api/v1/me/years/{year}/invoices/preview")
    public SavingsReport.InvoiceOutcome preview(@AuthenticationPrincipal Jwt jwt, @PathVariable String year,
                                                @Valid @RequestBody InvoiceRequest request) {
        return savings.preview(CurrentUser.id(jwt), year, request);
    }

    @GetMapping("/api/v1/me/years/{year}/invoices")
    public List<InvoiceView> list(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return savings.invoices(CurrentUser.id(jwt), year);
    }

    /** Replaces a saved bill. {@code moveTo} moves it to another tax year, e.g. when its date was corrected. */
    @PutMapping("/api/v1/me/years/{year}/invoices/{id}")
    @Transactional
    public InvoiceView update(@AuthenticationPrincipal Jwt jwt, @PathVariable String year, @PathVariable Long id,
                              @RequestParam(value = "moveTo", required = false) String moveTo,
                              @Valid @RequestBody InvoiceRequest request) {
        Long userId = CurrentUser.id(jwt);
        Invoice invoice = invoices.findByIdAndUserIdAndTaxYear(id, userId, year)
                .orElseThrow(InvoiceNotFoundException::new);
        String target = moveTo == null || moveTo.isBlank() ? year : moveTo;
        rules.require(target);
        invoice.update(target, request);
        if (request.category() == InvoiceCategory.RENT && request.rentMetro() != null) {
            profiles.setMetro(userId, target, request.rentMetro());
        }
        return InvoiceView.of(invoices.save(invoice));
    }

    @DeleteMapping("/api/v1/me/years/{year}/invoices/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String year, @PathVariable Long id) {
        Invoice invoice = invoices.findByIdAndUserIdAndTaxYear(id, CurrentUser.id(jwt), year)
                .orElseThrow(InvoiceNotFoundException::new);
        invoices.delete(invoice);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/me/years/{year}/savings")
    public SavingsReport savings(@AuthenticationPrincipal Jwt jwt, @PathVariable String year) {
        return savings.report(CurrentUser.id(jwt), year);
    }

    public static class InvoiceNotFoundException extends RuntimeException {
        public InvoiceNotFoundException() {
            super("Invoice not found.");
        }
    }
}
