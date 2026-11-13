package com.mark1.tax.training;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface Form16TrainingRepository extends MongoRepository<Form16Training, String> {

    Optional<Form16Training> findByUserIdAndTaxYear(Long userId, String taxYear);

    List<Form16Training> findByUserIdOrderByTaxYearAsc(Long userId);

    Optional<Form16Training> findByIdAndUserId(String id, Long userId);

    long deleteByUserId(Long userId);
}
