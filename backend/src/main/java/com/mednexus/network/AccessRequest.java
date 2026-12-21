package com.mednexus.network;

import com.mednexus.common.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** An institution asks a patient for temporary access to records created elsewhere. */
@Entity
@Table(name = "access_request")
@Getter
@Setter
public class AccessRequest extends BaseEntity {

    @Column(name = "global_patient_id", nullable = false)
    private Long globalPatientId;

    /** The institution that wants to read the records. */
    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(nullable = false, length = 200)
    private String purpose;

    /** Comma separated {@link AccessScope} names. */
    @Column(nullable = false, length = 100)
    private String scopes;

    @Column(name = "duration_hours", nullable = false)
    private int durationHours;

    /** REQUEST (asked by an institution) or REFERRAL (created by an accepted referral). */
    @Column(nullable = false, length = 10)
    private String source = "REQUEST";

    @Column(name = "referral_id")
    private Long referralId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AccessStatus status = AccessStatus.PENDING;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;
}
