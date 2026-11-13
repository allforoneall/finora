package com.mark1.tax.analytics;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ExtractionFeedbackRepository extends JpaRepository<ExtractionFeedback, Long> {

    @Query("""
            select f.source as source, f.field as field, count(f) as total,
                   sum(case when f.corrected = true then 1 else 0 end) as corrected
            from ExtractionFeedback f
            group by f.source, f.field
            order by f.source, f.field
            """)
    List<FieldSummary> summary();

    interface FieldSummary {
        String getSource();

        String getField();

        long getTotal();

        long getCorrected();
    }
}
