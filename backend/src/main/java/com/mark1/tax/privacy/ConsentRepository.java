package com.mark1.tax.privacy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsentRepository extends JpaRepository<Consent, Long> {

    Optional<Consent> findByUserIdAndPurpose(Long userId, ConsentPurpose purpose);

    List<Consent> findByUserId(Long userId);
}
