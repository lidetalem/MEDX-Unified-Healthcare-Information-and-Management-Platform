package com.mednexus.queue;

import com.mednexus.common.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "queue_entry")
@Getter
@Setter
public class QueueEntry extends TenantEntity {

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "appointment_id")
    private Long appointmentId;

    /** Set when the doctor starts the consultation from the queue. */
    @Column(name = "encounter_id")
    private Long encounterId;

    @Column(name = "queue_date", nullable = false)
    private LocalDate queueDate;

    @Column(name = "ticket_number", nullable = false)
    private int ticketNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private QueuePriority priority = QueuePriority.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QueueStatus status = QueueStatus.WAITING;

    @Column(length = 200)
    private String reason;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "called_at")
    private LocalDateTime calledAt;
}
