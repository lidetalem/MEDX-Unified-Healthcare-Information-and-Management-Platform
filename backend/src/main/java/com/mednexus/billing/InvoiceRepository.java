package com.mednexus.billing;

import com.mednexus.clinical.Encounter;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByIdAndInstitutionId(Long id, Long institutionId);

    /** Locks the invoice row so two cashiers cannot change or pay it at the same moment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.institutionId = :iid")
    Optional<Invoice> findForUpdate(@Param("id") Long id, @Param("iid") Long institutionId);

    boolean existsByEncounterIdAndStatusNot(Long encounterId, InvoiceStatus status);

    /** Atomically increments and returns the next invoice or receipt number of an institution. */
    @Query(value = """
            INSERT INTO billing_counter (institution_id, counter_type, last_number) VALUES (:iid, :type, 1)
            ON CONFLICT (institution_id, counter_type) DO UPDATE SET last_number = billing_counter.last_number + 1
            RETURNING last_number
            """, nativeQuery = true)
    Long nextNumber(@Param("iid") Long institutionId, @Param("type") String type);

    /** Consultations that do not have an active invoice yet, newest first. */
    @Query("""
            select e from Encounter e
            where e.institutionId = :iid
              and not exists (select 1 from Invoice i where i.encounterId = e.id
                              and i.status <> com.mednexus.billing.InvoiceStatus.VOID)
            order by e.visitDate desc
            """)
    List<Encounter> findEncountersToBill(@Param("iid") Long institutionId, Pageable pageable);

    /** Sum of unpaid balances; null when there are none. */
    @Query("select sum(i.total - i.amountPaid) from Invoice i where i.institutionId = :iid and i.status in :statuses")
    BigDecimal outstanding(@Param("iid") Long institutionId, @Param("statuses") Collection<InvoiceStatus> statuses);
}