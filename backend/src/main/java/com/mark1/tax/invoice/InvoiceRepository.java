package com.mark1.tax.invoice;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    List<Invoice> findByUserIdAndTaxYearOrderByInvoiceDateAscIdAsc(Long userId, String taxYear);

    Optional<Invoice> findByIdAndUserIdAndTaxYear(Long id, Long userId, String taxYear);
}
