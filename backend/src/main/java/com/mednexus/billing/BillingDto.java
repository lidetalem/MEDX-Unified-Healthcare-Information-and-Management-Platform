package com.mednexus.billing;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class BillingDto {

    private BillingDto() {}

    public record GenerateRequest(@NotNull(message = "Consultation is required") Long encounterId) {}

    public record AddItemRequest(
            @NotBlank(message = "Description is required") @Size(max = 200) String description,
            @Min(value = 1, message = "Quantity must be at least 1") @Max(1000) int quantity,
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            @Digits(integer = 8, fraction = 2) BigDecimal unitPrice) {}

    public record PaymentRequest(
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull(message = "Payment method is required") PaymentMethod method,
            @Size(max = 80) String reference) {}

    public record VoidRequest(@Size(max = 200) String reason) {}

    public record ItemResponse(Long id, ItemCategory category, String description, int quantity,
                               BigDecimal unitPrice, BigDecimal lineTotal,
                               ChargeStatus paymentStatus, BigDecimal paidAmount, AuthorizationType authType,
                               String authReason) {}

    public record PaymentResponse(Long id, String receiptNo, BigDecimal amount, PaymentMethod method,
                                  String reference, String receivedByName, LocalDateTime paidAt) {}

    public record InvoiceResponse(
            Long id, String invoiceNo, Long patientId, String patientName, String patientMrn, Long encounterId,
            InvoiceStatus status, BigDecimal total, BigDecimal paid, BigDecimal balance, String voidReason,
            String createdByName, LocalDateTime createdAt, List<ItemResponse> items, List<PaymentResponse> payments) {}

    public record ReceiptResponse(
            String receiptNo, LocalDateTime paidAt, BigDecimal amount, PaymentMethod method, String reference,
            String receivedByName, String institutionName, String invoiceNo, String patientName, String patientMrn,
            BigDecimal invoiceTotal, BigDecimal paidToDate, BigDecimal balance, List<ItemResponse> items) {}

    public record UnbilledResponse(Long encounterId, Long patientId, String patientName, String patientMrn,
                                   String doctorName, LocalDateTime completedAt) {}
}
