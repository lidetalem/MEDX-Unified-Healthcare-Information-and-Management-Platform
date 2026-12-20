package com.mednexus.audit;

import com.mednexus.common.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','INSTITUTION_ADMIN')")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService service;

    @GetMapping("/logs")
    public PageResponse<AuditDto.Entry> logs(
            @RequestParam(required = false) Long institutionId,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.list(institutionId, username, action, entityType, outcome, patientId, from, to,
                Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @GetMapping("/summary")
    public AuditDto.Summary summary(@RequestParam(required = false) Long institutionId) {
        return service.summary(institutionId);
    }
}