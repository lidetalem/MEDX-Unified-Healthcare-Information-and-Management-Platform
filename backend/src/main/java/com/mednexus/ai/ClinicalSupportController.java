package com.mednexus.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai/clinical-support")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class ClinicalSupportController {

    private final ClinicalSupportService service;

    /** Instant rule-based alerts. Pass summary=true to also ask the language model (slower). */
    @GetMapping("/{encounterId}")
    public ClinicalSupportDto.Response analyse(@PathVariable Long encounterId,
                                               @RequestParam(defaultValue = "false") boolean summary) {
        return service.analyse(encounterId, summary);
    }
}
