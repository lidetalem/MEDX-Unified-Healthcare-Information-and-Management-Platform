package com.mednexus.referral;

import com.mednexus.laboratory.LabPriority;
import com.mednexus.network.AccessScope;
import jakarta.validation.constraints.*;

import java.time.LocalDateTime;
import java.util.List;

public final class ReferralDto {

    private ReferralDto() {}

    public record CreateRequest(
            @NotNull(message = "Consultation is required") Long encounterId,
            Long toInstitutionId,
            Long toDepartmentId,
            Long toDoctorId,
            @Size(max = 100) String specialty,
            @NotBlank(message = "Reason for referral is required") @Size(max = 500) String reason,
            List<AccessScope> attachments,
            LabPriority urgency) {}

    public record RespondRequest(@Size(max = 300) String note) {}

    public record InstitutionOption(Long id, String name, String type, String city) {}

    public record Response(
            Long id, String direction, Long encounterId, Long patientId, String patientName, String patientMrn,
            /** The receiving institution's own record of the patient, once the referral is accepted. */
            Long localPatientId,
            String fromInstitutionName, String toInstitutionName, String toDepartmentName, String toDoctorName,
            String specialty, String reason, List<AccessScope> attachments, LabPriority urgency,
            ReferralStatus status, String referredByName, String responseNote, String respondedByName,
            LocalDateTime createdAt, LocalDateTime respondedAt) {}
}
