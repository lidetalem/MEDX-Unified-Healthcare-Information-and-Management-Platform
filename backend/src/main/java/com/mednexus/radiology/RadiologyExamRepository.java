package com.mednexus.radiology;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RadiologyExamRepository extends JpaRepository<RadiologyExam, Long> {
    Optional<RadiologyExam> findByIdAndInstitutionId(Long id, Long institutionId);
    List<RadiologyExam> findByInstitutionIdOrderByModalityAscNameAsc(Long institutionId);
    List<RadiologyExam> findByInstitutionIdAndActiveTrueOrderByModalityAscNameAsc(Long institutionId);
    boolean existsByInstitutionIdAndNameIgnoreCase(Long institutionId, String name);
    boolean existsByInstitutionIdAndNameIgnoreCaseAndIdNot(Long institutionId, String name, Long id);
}
