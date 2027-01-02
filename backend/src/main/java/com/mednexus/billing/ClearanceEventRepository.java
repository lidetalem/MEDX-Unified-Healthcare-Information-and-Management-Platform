package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClearanceEventRepository extends JpaRepository<ClearanceEvent, Long> {
    List<ClearanceEvent> findByInstitutionIdAndInvoiceIdOrderByIdAsc(Long institutionId, Long invoiceId);
    boolean existsByInvoiceItemIdAndAction(Long invoiceItemId, ClearanceAction action);
}
