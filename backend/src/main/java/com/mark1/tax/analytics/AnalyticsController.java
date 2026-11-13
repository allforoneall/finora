package com.mark1.tax.analytics;

import com.mark1.tax.account.CurrentUser;
import com.mark1.tax.engine.TaxProfile;
import com.mark1.tax.profile.ProfileService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AnalyticsController {

    private static final Logger audit = LoggerFactory.getLogger("mark1.audit");

    private final FeedbackService feedback;
    private final ProfileService profiles;
    private final ExtractionFeedbackRepository feedbackRows;
    private final RecommendationEventRepository events;

    public AnalyticsController(FeedbackService feedback, ProfileService profiles,
                               ExtractionFeedbackRepository feedbackRows, RecommendationEventRepository events) {
        this.feedback = feedback;
        this.profiles = profiles;
        this.feedbackRows = feedbackRows;
        this.events = events;
    }

    @PostMapping("/api/v1/me/years/{year}/recommendations/events")
    public Recorded event(@AuthenticationPrincipal Jwt jwt, @PathVariable String year, @Valid @RequestBody EventRequest request) {
        Long userId = CurrentUser.id(jwt);
        TaxProfile profile = profiles.find(userId, year).map(ProfileService.ProfileView::profile).orElse(null);
        return new Recorded(feedback.recordEvent(userId, year, request.recommendationId(), request.action(), profile));
    }

    @GetMapping("/api/v1/admin/analytics/recommendations")
    public List<RecommendationEventRepository.ActionCount> recommendationCounts(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : view recommendation analytics", jwt.getId());
        return events.counts();
    }

    @GetMapping("/api/v1/admin/analytics/feedback")
    public List<FieldAccuracy> feedbackSummary(@AuthenticationPrincipal Jwt jwt) {
        audit.info("admin token {} : view extraction feedback", jwt.getId());
        return feedbackRows.summary().stream()
                .map(row -> new FieldAccuracy(row.getSource(), row.getField(), row.getTotal(), row.getCorrected(),
                        row.getTotal() == 0 ? 0 : Math.round(1000.0 * (row.getTotal() - row.getCorrected()) / row.getTotal()) / 10.0))
                .toList();
    }

    public record EventRequest(@NotBlank @Size(max = 40) String recommendationId, @NotNull RecommendationEvent.Action action) {
    }

    public record Recorded(boolean recorded) {
    }

    public record FieldAccuracy(String source, String field, long reviewed, long corrected, double accuracyPercent) {
    }
}
