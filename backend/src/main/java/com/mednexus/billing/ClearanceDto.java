package com.mednexus.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class ClearanceDto {

    private ClearanceDto() {}

    public record AuthorizeRequest(
            @NotNull(message = "Approval type is required") AuthorizationType type,
            @NotBlank(message = "Reason is required") @Size(min = 5, max = 300, message = "Reason must be 5 to 300 characters") String reason,
            @Size(max = 80) String reference) {}

    public record RevokeRequest(
            @NotBlank(message = "Reason is required") @Size(min = 5, max = 300, message = "Reason must be 5 to 300 characters") String reason) {}

    public record ChargeResponse(Long itemId, Long invoiceId, SourceType sourceType, Long sourceId, String description,
                                 int quantity, BigDecimal amount, BigDecimal paidAmount, ChargeStatus status,
                                 AuthorizationType authType, String authReason) {}

    public record EventResponse(Long id, ClearanceAction action, String basis, String description, BigDecimal amount,
                                String reason, String staffName, LocalDateTime at) {}

    public record BalanceResponse(Long patientId, String patientName, String patientMrn, long openInvoices,
                                  BigDecimal balance) {}
}
