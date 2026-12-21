package com.mednexus.network;

import com.mednexus.clinical.EncounterStatus;
import com.mednexus.laboratory.ResultFlag;
import com.mednexus.patient.Gender;
import com.mednexus.pharmacy.PrescriptionStatus;
import com.mednexus.radiology.Modality;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class NetworkDto {

    private NetworkDto() {}

    // ---------- identity ----------

    public record IdentityMatch(Long globalPatientId, String globalId, String fullName, Gender gender,
                                LocalDate dateOfBirth, String maskedPhone, boolean registeredHere,
                                Long localPatientId, boolean hasPortalAccount, int institutionCount) {}

    public record LinkRequest(@NotNull(message = "Select a patient") Long globalPatientId) {}

    public record ActivationRequest(
            @NotBlank(message = "Patient ID is required") String globalId,
            @NotBlank(message = "Activation code is required") String activationCode,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,50}$",
                    message = "Username: 3-50 letters, digits, dot, dash or underscore") String username,
            @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 8, max = 72, message = "Password must be 8-72 characters") String password) {}

    public record ActivationCodeResponse(String activationCode, LocalDateTime expiresAt) {}

    // ---------- access requests ----------

    public record AccessCreateRequest(
            @NotNull(message = "Patient is required") Long patientId,
            @NotBlank(message = "State the purpose of the request") @Size(max = 200) String purpose,
            @NotEmpty(message = "Select at least one type of information") List<AccessScope> scopes,
            @Min(value = 1, message = "Duration must be at least 1 hour")
            @Max(value = 720, message = "Duration cannot exceed 30 days") Integer durationHours) {}

    public record AccessResponse(
            Long id, Long patientId, String patientName, String patientMrn, String globalId,
            Long institutionId, String institutionName, String requestedByName, String purpose,
            List<AccessScope> scopes, int durationHours, String source, AccessStatus status,
            LocalDateTime requestedAt, LocalDateTime decidedAt, LocalDateTime expiresAt) {}

    // ---------- records ----------

    public record EncounterRecord(Long id, String institutionName, LocalDateTime visitDate, String doctorName,
                                  String chiefComplaint, String diagnosis, String notes, EncounterStatus status) {}

    public record LabRecord(String institutionName, String testName, String value, String unit,
                            String referenceRange, ResultFlag flag, LocalDateTime resultedAt) {}

    public record ImagingRecord(String institutionName, String examName, Modality modality, String bodyPart,
                                String findings, String impression, LocalDateTime reportedAt) {}

    public record PrescriptionRecord(String institutionName, LocalDateTime prescribedAt, String doctorName,
                                     PrescriptionStatus status, List<String> items) {}

    public record InvoiceRecord(String institutionName, String invoiceNo, BigDecimal total, BigDecimal paid,
                                String status, LocalDateTime createdAt) {}

    public record RecordsResponse(List<AccessScope> scopes, List<EncounterRecord> encounters,
                                  List<LabRecord> labResults, List<ImagingRecord> imaging,
                                  List<PrescriptionRecord> prescriptions, List<InvoiceRecord> invoices) {}

    // ---------- patient portal ----------

    public record Profile(String globalId, String fullName, Gender gender, LocalDate dateOfBirth, String phone,
                          List<String> institutions) {}
}
