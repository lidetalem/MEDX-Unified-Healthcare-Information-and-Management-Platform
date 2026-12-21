package com.mednexus.network;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, Long> {

    List<AccessRequest> findByGlobalPatientIdOrderByRequestedAtDescIdDesc(Long globalPatientId);

    List<AccessRequest> findByInstitutionIdOrderByRequestedAtDescIdDesc(Long institutionId);

    Optional<AccessRequest> findByIdAndInstitutionId(Long id, Long institutionId);

    Optional<AccessRequest> findByIdAndGlobalPatientId(Long id, Long globalPatientId);

    boolean existsByGlobalPatientIdAndInstitutionIdAndStatus(Long globalPatientId, Long institutionId, AccessStatus status);

    List<AccessRequest> findByGlobalPatientIdAndInstitutionIdAndStatusAndExpiresAtAfter(
            Long globalPatientId, Long institutionId, AccessStatus status, LocalDateTime now);
}
