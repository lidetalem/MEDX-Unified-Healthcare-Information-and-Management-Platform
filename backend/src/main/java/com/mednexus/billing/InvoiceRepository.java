package com.mednexus.billing;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByIdAndInstitutionId(Long id, Long institutionId);

    Optional<Invoice> findFirstByEncounterIdAndStatusNot(Long encounterId, InvoiceStatus status);

    List<Invoice> findByPatientIdInOrderByCreatedAtDescIdDesc(Collection<Long> patientIds);

    @Query("select coalesce(sum(i.total - i.paid), 0) from Invoice i where i.institutionId = :iid and i.status in :statuses")
    java.math.BigDecimal outstanding(@Param("iid") Long institutionId, @Param("statuses") Collection<InvoiceStatus> statuses);

    List<Invoice> findByInstitutionIdAndStatusIn(Long institutionId, Collection<InvoiceStatus> statuses);

    /** Locks the invoice row so two cashiers cannot record payments on it at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.institutionId = :iid")
    Optional<Invoice> findForUpdate(@Param("id") Long id, @Param("iid") Long institutionId);
}
