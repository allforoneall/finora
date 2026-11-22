package com.mark1.tax.formats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface Form16FormatRepository extends JpaRepository<Form16Format, Long> {

    List<Form16Format> findAllByOrderByCaseNumberAsc();

    Optional<Form16Format> findBySignature(String signature);

    @Query("select coalesce(max(f.caseNumber), 0) from Form16Format f")
    int maxCaseNumber();
}
