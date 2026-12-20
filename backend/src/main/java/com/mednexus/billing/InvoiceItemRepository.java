package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {
    List<InvoiceItem> findByInvoiceIdOrderByIdAsc(Long invoiceId);
    Optional<InvoiceItem> findByIdAndInvoiceId(Long id, Long invoiceId);
}