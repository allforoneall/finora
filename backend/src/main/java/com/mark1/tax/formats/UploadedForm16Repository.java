package com.mark1.tax.formats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface UploadedForm16Repository extends JpaRepository<UploadedForm16, Long> {

    List<UploadedForm16> findByFormatCaseAndLearnableTrue(String formatCase);

    List<UploadedForm16> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("select u.formatCase as formatCase, count(u) as uploads from UploadedForm16 u group by u.formatCase order by u.formatCase")
    List<CaseCount> countByCase();

    interface CaseCount {
        String getFormatCase();

        long getUploads();
    }
}
