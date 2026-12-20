package com.mednexus.billing;

import com.mednexus.clinical.EncounterStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class BillingDto {

    private BillingDto() {}

    // ---------- service catalog ----------

    public record ServiceRequest(
            @NotBlank(message = "Service name is required") @Size(max = 100) String name,
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.00", message = "Price cannot be negative")
            @Digits(integer = 8, fraction = 2) BigDecimal price,
            boolean autoAdd) {}

    public record ServiceResponse(Long id, String name, BigDecimal price, boolean autoAdd, boolean active) {
        public static ServiceResponse from(ServiceItem s) {
            return new ServiceResponse(s.getId(), s.getName(), s.getPrice(), s.isAutoAdd(), s.isActive());
        }
    }

    // ---------- invoices ----------

    public record CreateInvoiceRequest(
            @NotNull(message = "Consultation is required") Long encounterId,
            List<Long> serviceIds) {}

    public record AddItemRequest(
            @NotNull(message = "Select a service") Long serviceId,
            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 100, message = "Quantity is too large") Integer quantity) {}

    public record PaymentRequest(
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            @Digits(integer = 10, fraction = 2, message = "Amount allows two decimal places") BigDecimal amount,
            @NotNull(message = "Payment method is required") PaymentMethod method,
            @Size(max = 100) String reference) {}

    public record VoidRequest(
            @NotBlank(message = "A reason is required") @Size(max = 200) String reason) {}

    public record ItemResponse(Long id, ItemType itemType, String description, int quantity,
                               BigDecimal unitPrice, BigDecimal lineTotal, boolean removable) {
        public static ItemResponse from(InvoiceItem i) {
            return new ItemResponse(i.getId(), i.getItemType(), i.getDescription(), i.getQuantity(),
                    i.getUnitPrice(), i.getLineTotal(), i.getItemType() == ItemType.SERVICE);
        }
    }

    public record PaymentResponse(Long id, String receiptNo, BigDecimal amount, PaymentMethod method,
                                  String reference, LocalDateTime paidAt, String receivedByName) {}

    public record InvoiceSummary(Long id, String invoiceNo, Long patientId, String patientName, String patientMrn,
                                 InvoiceStatus status, BigDecimal total, BigDecimal amountPaid,
                                 BigDecimal balance, LocalDateTime createdAt) {}

    public record InvoiceResponse(Long id, String invoiceNo, Long patientId, String patientName, String patientMrn,
                                  Long encounterId, String doctorName, LocalDateTime visitDate,
                                  InvoiceStatus status, BigDecimal total, BigDecimal amountPaid, BigDecimal balance,
                                  LocalDateTime createdAt, String createdByName, String voidReason,
                                  LocalDateTime voidedAt, List<ItemResponse> items, List<PaymentResponse> payments) {}

    public record ToBill(Long encounterId, Long patientId, String patientName, String patientMrn,
                         String doctorName, LocalDateTime visitDate, EncounterStatus encounterStatus) {}

    public record Summary(LocalDate date, BigDecimal collected, long paymentCount,
                          Map<String, BigDecimal> byMethod, BigDecimal outstanding) {}
}