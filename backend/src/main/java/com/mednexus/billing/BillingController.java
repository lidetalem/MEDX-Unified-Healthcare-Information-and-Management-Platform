package com.mednexus.billing;

import com.mednexus.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class BillingController {

    private static final String VIEW = "hasAnyRole('INSTITUTION_ADMIN','CASHIER')";
    private static final String CASHIER = "hasRole('CASHIER')";

    private final BillingService service;

    @GetMapping("/unbilled")
    @PreAuthorize(VIEW)
    public List<BillingDto.UnbilledResponse> unbilled() {
        return service.unbilled();
    }

    @GetMapping("/invoices")
    @PreAuthorize(VIEW)
    public PageResponse<BillingDto.InvoiceResponse> invoices(
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long encounterId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        return service.list(status, patientId, encounterId, Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize(VIEW)
    public BillingDto.InvoiceResponse invoice(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/invoices")
    @PreAuthorize(CASHIER)
    @ResponseStatus(HttpStatus.CREATED)
    public BillingDto.InvoiceResponse generate(@Valid @RequestBody BillingDto.GenerateRequest req) {
        return service.generate(req.encounterId());
    }

    @PostMapping("/invoices/{id}/items")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse addItem(@PathVariable Long id, @Valid @RequestBody BillingDto.AddItemRequest req) {
        return service.addItem(id, req);
    }

    @PostMapping("/invoices/{id}/payments")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse pay(@PathVariable Long id, @Valid @RequestBody BillingDto.PaymentRequest req) {
        return service.pay(id, req);
    }

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse voidInvoice(@PathVariable Long id, @Valid @RequestBody BillingDto.VoidRequest req) {
        return service.voidInvoice(id, req.reason());
    }

    @GetMapping("/payments/{id}/receipt")
    @PreAuthorize(VIEW)
    public BillingDto.ReceiptResponse receipt(@PathVariable Long id) {
        return service.receipt(id);
    }
}
