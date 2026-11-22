package com.mark1.tax.otp;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OneTimeCodeRepository extends JpaRepository<OneTimeCode, Long> {

    List<OneTimeCode> findByUserIdAndPurposeAndCreatedAtAfter(Long userId, OtpPurpose purpose, Instant after);

    Optional<OneTimeCode> findFirstByUserIdAndPurposeOrderByCreatedAtDesc(Long userId, OtpPurpose purpose);

    @Modifying
    @Query("delete from OneTimeCode c where c.createdAt < :before")
    int deleteCreatedBefore(@Param("before") Instant before);
}
