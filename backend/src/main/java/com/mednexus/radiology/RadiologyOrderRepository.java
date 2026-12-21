package com.mednexus.radiology;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RadiologyOrderRepository extends JpaRepository<RadiologyOrder, Long>, JpaSpecificationExecutor<RadiologyOrder> {
    Optional<RadiologyOrder> findByIdAndInstitutionId(Long id, Long institutionId);
    List<RadiologyOrder> findByPatientIdInAndStatusOrderByReportedAtDesc(Collection<Long> patientIds, RadiologyStatus status);
    List<RadiologyOrder> findByEncounterIdAndStatusNot(Long encounterId, RadiologyStatus status);
}
