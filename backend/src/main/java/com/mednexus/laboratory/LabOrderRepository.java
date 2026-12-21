package com.mednexus.laboratory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.Optional;

public interface LabOrderRepository extends JpaRepository<LabOrder, Long>, JpaSpecificationExecutor<LabOrder> {
    Optional<LabOrder> findByIdAndInstitutionId(Long id, Long institutionId);
    java.util.List<LabOrder> findByPatientIdInAndStatusOrderByOrderedAtDesc(Collection<Long> patientIds, LabOrderStatus status);
    java.util.List<LabOrder> findByEncounterIdAndStatusNot(Long encounterId, LabOrderStatus status);
    boolean existsByEncounterIdAndTestIdAndStatusIn(Long encounterId, Long testId, Collection<LabOrderStatus> statuses);
}