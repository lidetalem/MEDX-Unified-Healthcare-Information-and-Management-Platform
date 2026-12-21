package com.mednexus.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    long countByActionAndCreatedAtAfter(String action, LocalDateTime since);

    long countByInstitutionIdAndActionAndCreatedAtAfter(Long institutionId, String action, LocalDateTime since);

    long countByCreatedAtAfter(LocalDateTime since);

    long countByInstitutionIdAndCreatedAtAfter(Long institutionId, LocalDateTime since);
}
