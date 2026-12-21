package com.mednexus.network;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface GlobalPatientRepository extends JpaRepository<GlobalPatient, Long> {

    Optional<GlobalPatient> findByGlobalIdIgnoreCase(String globalId);

    Optional<GlobalPatient> findByNationalIdIgnoreCase(String nationalId);

    List<GlobalPatient> findByGlobalIdIgnoreCaseOrNationalIdIgnoreCaseOrPhone(String globalId, String nationalId, String phone);

    List<GlobalPatient> findByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
            String firstName, String lastName, LocalDate dateOfBirth);

    @Query(value = "select nextval('global_patient_seq')", nativeQuery = true)
    Long nextSequence();
}
