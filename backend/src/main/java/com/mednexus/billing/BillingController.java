package com.mednexus.billing;

import com.mednexus.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class BillingController {

    private static final String VIEW = "hasAnyRole('INSTITUTION_ADMIN','CASHIER','RECEPTIONIST')";
    private static final String CASHIER = "hasRole('CASHIER')";
    private static final String ADMIN = "hasRole('INSTITUTION_ADMIN')";
    private static final String FINANCE = "hasAnyRole('INSTITUTION_ADMIN','CASHIER')";

    private final BillingService service;

    // ---------- service catalog ----------

    @GetMapping("/services")
    @PreAuthorize(VIEW)
    public List<BillingDto.ServiceResponse> services(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return service.listServices(includeInactive);
    }

    @PostMapping("/services")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public BillingDto.ServiceResponse createService(@Valid @RequestBody BillingDto.ServiceRequest req) {
        return service.createService(req);
    }

    @PutMapping("/services/{id}")
    @PreAuthorize(ADMIN)
    public BillingDto.ServiceResponse updateService(@PathVariable Long id, @Valid @RequestBody BillingDto.ServiceRequest req) {
        return service.updateService(id, req);
    }

    @PatchMapping("/services/{id}/active")
    @PreAuthorize(ADMIN)
    public BillingDto.ServiceResponse setServiceActive(@PathVariable Long id, @RequestParam boolean value) {
        return service.setServiceActive(id, value);
    }

    // ---------- invoices ----------

    @GetMapping("/to-bill")
    @PreAuthorize(VIEW)
    public List<BillingDto.ToBill> toBill() {
        return service.toBill();
    }

    @GetMapping("/invoices")
    @PreAuthorize(VIEW)
    public PageResponse<BillingDto.InvoiceSummary> invoices(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(defaultValue = "false") boolean unpaid,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        return service.list(search, patientId, status, unpaid, Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize(VIEW)
    public BillingDto.InvoiceResponse invoice(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/invoices")
    @PreAuthorize(CASHIER)
    @ResponseStatus(HttpStatus.CREATED)
    public BillingDto.InvoiceResponse createInvoice(@Valid @RequestBody BillingDto.CreateInvoiceRequest req) {
        return service.createInvoice(req);
    }

    @PostMapping("/invoices/{id}/sync")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse sync(@PathVariable Long id) {
        return service.sync(id);
    }

    @PostMapping("/invoices/{id}/items")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse addService(@PathVariable Long id, @Valid @RequestBody BillingDto.AddItemRequest req) {
        return service.addService(id, req);
    }

    @DeleteMapping("/invoices/{id}/items/{itemId}")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse removeItem(@PathVariable Long id, @PathVariable Long itemId) {
        return service.removeItem(id, itemId);
    }

    @PostMapping("/invoices/{id}/payments")
    @PreAuthorize(CASHIER)
    public BillingDto.InvoiceResponse pay(@PathVariable Long id, @Valid @RequestBody BillingDto.PaymentRequest req) {
        return service.pay(id, req);
    }

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize(ADMIN)
    public BillingDto.InvoiceResponse voidInvoice(@PathVariable Long id, @Valid @RequestBody BillingDto.VoidRequest req) {
        return service.voidInvoice(id, req.reason());
    }

    // ---------- reports ----------

    @GetMapping("/summary")
    @PreAuthorize(FINANCE)
    public BillingDto.Summary summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.summary(date);
    }
}
