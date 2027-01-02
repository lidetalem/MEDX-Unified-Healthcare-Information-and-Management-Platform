package com.mednexus.pharmacy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CommonMedicationRepository extends JpaRepository<CommonMedication, Long> {
    List<CommonMedication> findByActiveTrueOrderByNameAsc();

    @Query("""
            select count(c) > 0 from CommonMedication c
            where lower(c.name) = lower(:name)
              and lower(coalesce(c.strength, '')) = lower(:strength)
              and c.form = :form
            """)
    boolean existsDuplicate(@Param("name") String name, @Param("strength") String strength,
                            @Param("form") MedicationForm form);
}
