package com.mednexus.radiology;

import com.mednexus.laboratory.LabPriority;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class RadiologyDto {

    private RadiologyDto() {}

    public record ExamRequest(
            @NotBlank(message = "Exam name is required") @Size(max = 100) String name,
            @NotNull(message = "Modality is required") Modality modality,
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.00", message = "Price cannot be negative")
            @Digits(integer = 8, fraction = 2) BigDecimal price) {}

    public record ExamResponse(Long id, String name, Modality modality, BigDecimal price, boolean active) {
        public static ExamResponse from(RadiologyExam e) {
            return new ExamResponse(e.getId(), e.getName(), e.getModality(), e.getPrice(), e.isActive());
        }
    }

    public record OrderRequest(
            @NotNull(message = "Consultation is required") Long encounterId,
            @NotNull(message = "Select an examination") Long examId,
            @NotBlank(message = "Body part is required") @Size(max = 80) String bodyPart,
            @NotBlank(message = "Clinical reason is required") @Size(max = 300) String clinicalReason,
            LabPriority priority) {}

    public record ScheduleRequest(@NotNull(message = "Choose a date and time") LocalDateTime scheduledAt) {}

    public record PerformRequest(@Size(max = 500) String techniqueNotes) {}

    public record ReportRequest(
            @NotBlank(message = "Findings are required") @Size(max = 3000) String findings,
            @NotBlank(message = "Impression is required") @Size(max = 1000) String impression) {}

    public record CancelRequest(@Size(max = 200) String reason) {}

    public record OrderResponse(
            Long id, Long encounterId, Long patientId, String patientName, String patientMrn,
            Long examId, String examName, Modality modality, String bodyPart, String clinicalReason,
            LabPriority priority, RadiologyStatus status, String cancelReason,
            Long orderedById, String orderedByName, LocalDateTime orderedAt, LocalDateTime scheduledAt,
            LocalDateTime performedAt, String performedByName, String techniqueNotes,
            String findings, String impression, LocalDateTime reportedAt, String reportedByName,
            long imageCount) {}
}
