package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByInvoiceIdOrderByIdAsc(Long invoiceId);

    /** Total paid on an invoice; null when there are no payments. */
    @Query("select sum(p.amount) from Payment p where p.invoiceId = :invoiceId")
    BigDecimal sumByInvoiceId(@Param("invoiceId") Long invoiceId);

    /** Rows of [method, total amount, number of payments] for a time window. */
    @Query("""
            select p.method, sum(p.amount), count(p) from Payment p
            where p.institutionId = :iid and p.paidAt >= :start and p.paidAt < :end
            group by p.method
            """)
    List<Object[]> summarize(@Param("iid") Long institutionId, @Param("start") LocalDateTime start,
                             @Param("end") LocalDateTime end);
}