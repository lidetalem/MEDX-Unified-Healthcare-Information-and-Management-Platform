package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByIdAndInstitutionId(Long id, Long institutionId);

    List<Payment> findByInvoiceIdOrderByIdAsc(Long invoiceId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.institutionId = :iid and p.paidAt >= :from and p.paidAt < :to")
    BigDecimal totalBetween(@Param("iid") Long institutionId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
