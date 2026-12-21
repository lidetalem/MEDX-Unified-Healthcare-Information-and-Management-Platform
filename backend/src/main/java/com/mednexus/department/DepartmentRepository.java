package com.mednexus.department;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    Optional<Department> findByIdAndInstitutionId(Long id, Long institutionId);
    List<Department> findByInstitutionIdOrderByNameAsc(Long institutionId);
    List<Department> findByInstitutionIdAndActiveTrueOrderByNameAsc(Long institutionId);
    boolean existsByInstitutionIdAndNameIgnoreCase(Long institutionId, String name);
    boolean existsByInstitutionIdAndNameIgnoreCaseAndIdNot(Long institutionId, String name, Long id);
}
