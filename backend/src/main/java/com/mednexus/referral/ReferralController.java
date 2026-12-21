package com.mednexus.referral;

import com.mednexus.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/referrals")
@RequiredArgsConstructor
public class ReferralController {

    private static final String VIEW = "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE','RECEPTIONIST')";
    private static final String RESPOND = "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','RECEPTIONIST')";

    private final ReferralService service;

    @GetMapping("/institutions")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','DOCTOR')")
    public List<ReferralDto.InstitutionOption> institutions() {
        return service.institutions();
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public PageResponse<ReferralDto.Response> list(
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) ReferralStatus status,
            @RequestParam(required = false) Long patientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        return service.list(direction, status, patientId, Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public ReferralDto.Response create(@Valid @RequestBody ReferralDto.CreateRequest req) {
        return service.create(req);
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize(RESPOND)
    public ReferralDto.Response accept(@PathVariable Long id, @Valid @RequestBody ReferralDto.RespondRequest req) {
        return service.accept(id, req.note());
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(RESPOND)
    public ReferralDto.Response reject(@PathVariable Long id, @Valid @RequestBody ReferralDto.RespondRequest req) {
        return service.reject(id, req.note());
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','DOCTOR')")
    public ReferralDto.Response complete(@PathVariable Long id, @Valid @RequestBody ReferralDto.RespondRequest req) {
        return service.complete(id, req.note());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('DOCTOR')")
    public ReferralDto.Response cancel(@PathVariable Long id) {
        return service.cancel(id);
    }
}
