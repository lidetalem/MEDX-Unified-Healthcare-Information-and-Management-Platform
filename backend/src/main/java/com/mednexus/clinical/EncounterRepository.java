package com.mednexus.clinical;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface EncounterRepository extends JpaRepository<Encounter, Long>, JpaSpecificationExecutor<Encounter> {

    Optional<Encounter> findByIdAndInstitutionId(Long id, Long institutionId);
    java.util.List<Encounter> findByPatientIdInOrderByVisitDateDesc(java.util.Collection<Long> patientIds);

    Optional<Encounter> findByAppointmentIdAndInstitutionId(Long appointmentId, Long institutionId);

    /** An already open walk-in consultation of the same patient and doctor (prevents duplicates). */
    Optional<Encounter> findFirstByInstitutionIdAndPatientIdAndDoctorIdAndStatusAndAppointmentIdIsNull(
            Long institutionId, Long patientId, Long doctorId, EncounterStatus status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "select e from Encounter e where e.id = :id and e.institutionId = :iid")
    java.util.Optional<Encounter> lockByIdAndInstitutionId(
            @org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("iid") Long institutionId);

    boolean existsByInstitutionIdAndPatientIdAndStatus(Long institutionId, Long patientId, EncounterStatus status);
}
