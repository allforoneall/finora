package com.mark1.tax.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SavedProfileRepository extends JpaRepository<SavedProfile, Long> {

    Optional<SavedProfile> findByUserIdAndTaxYear(Long userId, String taxYear);

    List<SavedProfile> findByUserIdOrderByTaxYearAsc(Long userId);
}
