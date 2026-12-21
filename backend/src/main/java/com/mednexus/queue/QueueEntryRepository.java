package com.mednexus.queue;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, Long>, JpaSpecificationExecutor<QueueEntry> {

    Optional<QueueEntry> findByIdAndInstitutionId(Long id, Long institutionId);

    Optional<QueueEntry> findFirstByEncounterId(Long encounterId);

    List<QueueEntry> findByPatientIdInAndQueueDateAndStatusIn(
            Collection<Long> patientIds, LocalDate date, Collection<QueueStatus> statuses);

    List<QueueEntry> findByInstitutionIdAndDoctorIdAndQueueDateAndStatusIn(
            Long institutionId, Long doctorId, LocalDate date, Collection<QueueStatus> statuses);

    /** Atomically hands out the next ticket number of a department for a day. */
    @Query(value = """
            INSERT INTO queue_counter (institution_id, department_id, queue_date, last_number)
            VALUES (:iid, :did, :day, 1)
            ON CONFLICT (institution_id, department_id, queue_date)
            DO UPDATE SET last_number = queue_counter.last_number + 1
            RETURNING last_number
            """, nativeQuery = true)
    Integer nextTicket(@Param("iid") Long institutionId, @Param("did") Long departmentId, @Param("day") LocalDate day);
}
