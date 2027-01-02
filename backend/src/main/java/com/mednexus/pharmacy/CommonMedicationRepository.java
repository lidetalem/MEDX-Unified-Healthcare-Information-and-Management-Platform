package com.mednexus.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommonMedicationRepository extends JpaRepository<CommonMedication, Long> {
    List<CommonMedication> findByActiveTrueOrderByNameAsc();

    boolean existsByNameIgnoreCaseAndStrengthIgnoreCaseAndForm(
            String name, String strength, MedicationForm form);
}
