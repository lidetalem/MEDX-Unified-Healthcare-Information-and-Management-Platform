package com.mednexus.referral;

import com.mednexus.common.TenantEntity;
import com.mednexus.laboratory.LabPriority;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** A doctor sends a patient to another department, doctor or institution. institutionId = the sender. */
@Entity
@Table(name = "referral")
@Getter
@Setter
public class Referral extends TenantEntity {

    @Column(name = "encounter_id", nullable = false)
    private Long encounterId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "global_patient_id", nullable = false)
    private Long globalPatientId;

    /** Null for an internal referral inside the same institution. */
    @Column(name = "to_institution_id")
    private Long toInstitutionId;

    @Column(name = "to_department_id")
    private Long toDepartmentId;

    @Column(name = "to_doctor_id")
    private Long toDoctorId;

    @Column(length = 100)
    private String specialty;

    @Column(nullable = false, length = 500)
    private String reason;

    /** Comma separated AccessScope names that the receiving side may read. */
    @Column(length = 100)
    private String attachments;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LabPriority urgency = LabPriority.ROUTINE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ReferralStatus status = ReferralStatus.PENDING;

    @Column(name = "referred_by", nullable = false)
    private Long referredBy;

    @Column(name = "response_note", length = 300)
    private String responseNote;

    @Column(name = "responded_by")
    private Long respondedBy;

    @Column(name = "responded_at")
    private LocalDateTime respondedAt;
}
