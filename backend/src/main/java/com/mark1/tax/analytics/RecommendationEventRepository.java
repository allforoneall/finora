package com.mark1.tax.analytics;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RecommendationEventRepository extends JpaRepository<RecommendationEvent, Long> {

    @Query("""
            select e.recommendationId as recommendationId, e.action as action, count(e) as total
            from RecommendationEvent e
            group by e.recommendationId, e.action
            order by e.recommendationId, e.action
            """)
    List<ActionCount> counts();

    interface ActionCount {
        String getRecommendationId();

        RecommendationEvent.Action getAction();

        long getTotal();
    }
}
