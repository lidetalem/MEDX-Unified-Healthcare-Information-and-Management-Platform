package com.mednexus.institution;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class InstitutionDto {

    private InstitutionDto() {}

    public record Request(
            @NotBlank(message = "Name is required") @Size(max = 150) String name,
            @Size(max = 30) String type,
            @Size(max = 60) String region,
            @Size(max = 60) String city,
            @Size(max = 20) String phone,
            @Size(max = 50) String licenseNo,
            @Email @Size(max = 120) String contactEmail,
            @DecimalMin(value = "0.00", message = "Consultation fee cannot be negative")
            @Digits(integer = 8, fraction = 2) BigDecimal consultationFee) {}

    /** Public self-registration: institution details plus the first administrator account. */
    public record RegisterRequest(
            @NotBlank(message = "Institution name is required") @Size(max = 150) String name,
            @Size(max = 30) String type,
            @Size(max = 60) String region,
            @Size(max = 60) String city,
            @Size(max = 20) String phone,
            @NotBlank(message = "License number is required") @Size(max = 50) String licenseNo,
            @NotBlank(message = "Contact email is required") @Email @Size(max = 120) String contactEmail,
            @NotBlank(message = "Administrator name is required") @Size(max = 120) String adminFullName,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,50}$",
                    message = "Username: 3-50 letters, digits, dot, dash or underscore") String adminUsername,
            @NotBlank @Size(min = 8, max = 72, message = "Password must be 8-72 characters") String adminPassword) {}

    public record RejectRequest(@Size(max = 200) String reason) {}

    public record Response(
            Long id, String name, String type, String region, String city,
            String phone, String licenseNo, String contactEmail, BigDecimal consultationFee,
            InstitutionStatus status, boolean active, LocalDateTime createdAt) {

        public static Response from(Institution i) {
            return new Response(i.getId(), i.getName(), i.getType(), i.getRegion(), i.getCity(),
                    i.getPhone(), i.getLicenseNo(), i.getContactEmail(), i.getConsultationFee(),
                    i.getStatus(), i.isActive(), i.getCreatedAt());
        }
    }
}
