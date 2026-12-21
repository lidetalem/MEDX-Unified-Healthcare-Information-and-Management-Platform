package com.mednexus.radiology;

import com.mednexus.common.TenantEntity;
import com.mednexus.laboratory.LabPriority;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "radiology_order")
@Getter
@Setter
public class RadiologyOrder extends TenantEntity {

    @Column(name = "encounter_id", nullable = false)
    private Long encounterId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    /** Snapshots: later catalog edits never change past orders. */
    @Column(name = "exam_name", nullable = false, length = 100)
    private String examName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Modality modality;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "body_part", nullable = false, length = 80)
    private String bodyPart;

    @Column(name = "clinical_reason", nullable = false, length = 300)
    private String clinicalReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LabPriority priority = LabPriority.ROUTINE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private RadiologyStatus status = RadiologyStatus.ORDERED;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @Column(name = "ordered_by", nullable = false)
    private Long orderedBy;

    @Column(name = "ordered_at", nullable = false)
    private LocalDateTime orderedAt;

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "performed_at")
    private LocalDateTime performedAt;

    @Column(name = "performed_by")
    private Long performedBy;

    @Column(name = "technique_notes", length = 500)
    private String techniqueNotes;

    @Column(length = 3000)
    private String findings;

    @Column(length = 1000)
    private String impression;

    @Column(name = "reported_at")
    private LocalDateTime reportedAt;

    @Column(name = "reported_by")
    private Long reportedBy;
}
