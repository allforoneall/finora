package com.mark1.tax.training;

import com.mark1.tax.account.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class TrainingController {

    private static final Logger audit = LoggerFactory.getLogger("mark1.audit");

    private final TrainingStore store;

    public TrainingController(TrainingStore store) {
        this.store = store;
    }

    @GetMapping("/api/v1/me/form16-documents")
    public List<TrainingStore.DocumentView> mine(@AuthenticationPrincipal Jwt jwt) {
        return store.list(CurrentUser.id(jwt));
    }

    @DeleteMapping("/api/v1/me/form16-documents/{id}")
    public ResponseEntity<Void> deleteMine(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        store.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/admin/training/form16")
    public List<TrainingStore.AdminDocumentView> all(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : list training Form 16s", jwt.getId());
        return store.all();
    }

    @GetMapping("/api/v1/admin/training/form16/evaluation")
    public TrainingStore.Evaluation evaluate(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : run Form 16 parser evaluation", jwt.getId());
        return store.evaluate();
    }

    @GetMapping("/api/v1/admin/training/form16/{id}")
    public TrainingStore.TrainingRecord record(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        audit.info("admin token {} : read training Form 16 {} with identity fields", jwt.getId(), id);
        return store.record(id);
    }

    @GetMapping("/api/v1/admin/training/form16/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        audit.info("admin token {} : download training Form 16 {}", jwt.getId(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"form16-" + id + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(store.pdf(id));
    }
}
