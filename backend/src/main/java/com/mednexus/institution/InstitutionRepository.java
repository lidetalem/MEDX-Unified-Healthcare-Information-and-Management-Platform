package com.mednexus.institution;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InstitutionRepository extends JpaRepository<Institution, Long> {
    java.util.List<Institution> findByStatusAndActiveTrueOrderByNameAsc(InstitutionStatus status);
    boolean existsByLicenseNo(String licenseNo);
    boolean existsByLicenseNoAndIdNot(String licenseNo, Long id);
}