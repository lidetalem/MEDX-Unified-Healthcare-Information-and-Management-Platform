package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {
    List<InvoiceItem> findByInvoiceIdOrderByIdAsc(Long invoiceId);
    List<InvoiceItem> findByInvoiceIdIn(Collection<Long> invoiceIds);
    java.util.Optional<InvoiceItem> findByIdAndInstitutionId(Long id, Long institutionId);
    List<InvoiceItem> findByInstitutionIdAndSourceTypeAndSourceIdIn(Long institutionId, SourceType sourceType,
                                                                    Collection<Long> sourceIds);
}
