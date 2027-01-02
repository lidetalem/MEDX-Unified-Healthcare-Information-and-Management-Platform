package com.mednexus.billing;

import com.mednexus.common.ApiException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/clearance")
@RequiredArgsConstructor
public class ClearanceController {

    private static final String STAFF =
            "hasAnyRole('INSTITUTION_ADMIN','CASHIER','DOCTOR','NURSE','LAB_TECHNICIAN','PHARMACIST')";
    private static final String GRANT = "hasAnyRole('INSTITUTION_ADMIN','CASHIER','DOCTOR')";

    private final ChargeService service;
    private final BillingService billing;

    @GetMapping("/status")
    @PreAuthorize(STAFF)
    public List<ClearanceDto.ChargeResponse> status(@RequestParam SourceType type, @RequestParam List<Long> ids) {
        if (ids.size() > 200) throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid request");
        return service.bySource(type, ids);
    }

    @GetMapping("/encounters/{id}")
    @PreAuthorize(STAFF)
    public List<ClearanceDto.ChargeResponse> encounter(@PathVariable Long id) {
        return service.byEncounter(id);
    }

    @PostMapping("/charges/{itemId}/authorize")
    @PreAuthorize(GRANT)
    public ClearanceDto.ChargeResponse authorize(@PathVariable Long itemId,
                                                 @Valid @RequestBody ClearanceDto.AuthorizeRequest req) {
        return service.authorize(itemId, req);
    }

    @PostMapping("/charges/{itemId}/revoke")
    @PreAuthorize(GRANT)
    public ClearanceDto.ChargeResponse revoke(@PathVariable Long itemId,
                                              @Valid @RequestBody ClearanceDto.RevokeRequest req) {
        return service.revoke(itemId, req.reason());
    }

    @GetMapping("/invoices/{id}/history")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','CASHIER')")
    public List<ClearanceDto.EventResponse> history(@PathVariable Long id) {
        return billing.history(id);
    }

    @GetMapping("/balances")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','CASHIER')")
    public List<ClearanceDto.BalanceResponse> balances() {
        return billing.balances();
    }
}
