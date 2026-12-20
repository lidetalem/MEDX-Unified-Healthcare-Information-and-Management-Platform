package com.mednexus.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceItemRepository extends JpaRepository<ServiceItem, Long> {
    Optional<ServiceItem> findByIdAndInstitutionId(Long id, Long institutionId);
    List<ServiceItem> findByInstitutionIdOrderByNameAsc(Long institutionId);
    List<ServiceItem> findByInstitutionIdAndActiveTrueOrderByNameAsc(Long institutionId);
    List<ServiceItem> findByInstitutionIdAndActiveTrueAndAutoAddTrueOrderByNameAsc(Long institutionId);
    boolean existsByInstitutionIdAndNameIgnoreCase(Long institutionId, String name);
    boolean existsByInstitutionIdAndNameIgnoreCaseAndIdNot(Long institutionId, String name, Long id);
}