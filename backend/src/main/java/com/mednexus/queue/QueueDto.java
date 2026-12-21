package com.mednexus.queue;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class QueueDto {

    private QueueDto() {}

    public record JoinRequest(
            @NotNull(message = "Patient is required") Long patientId,
            @NotNull(message = "Department is required") Long departmentId,
            @NotNull(message = "Doctor is required") Long doctorId,
            Long appointmentId,
            QueuePriority priority,
            @Size(max = 200) String reason) {}

    public record TransferRequest(Long departmentId, @NotNull(message = "Doctor is required") Long doctorId) {}

    public record PriorityRequest(@NotNull(message = "Priority is required") QueuePriority priority) {}

    public record DoctorOption(Long id, String name, Long departmentId, long waiting) {}

    public record Response(
            Long id, Long patientId, String patientName, String patientMrn,
            Long departmentId, String departmentName, Long doctorId, String doctorName,
            Long appointmentId, Long encounterId, LocalDate queueDate, int ticketNumber, String ticket,
            QueuePriority priority, QueueStatus status, String reason,
            LocalDateTime createdAt, LocalDateTime calledAt, Integer ahead) {}

    /** What the patient sees on their own dashboard. */
    public record TicketResponse(Long id, String institutionName, String departmentName, String doctorName,
                                 String ticket, QueueStatus status, QueuePriority priority, int ahead) {}

    public static String ticketLabel(String departmentName, int number) {
        String letters = departmentName == null ? "" : departmentName.replaceAll("[^A-Za-z]", "").toUpperCase();
        String prefix = letters.isEmpty() ? "Q" : letters.substring(0, Math.min(2, letters.length()));
        return String.format("%s-%03d", prefix, number);
    }
}
