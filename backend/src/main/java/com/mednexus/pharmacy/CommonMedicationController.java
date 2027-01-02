package com.mednexus.pharmacy;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/common-medications")
@RequiredArgsConstructor
public class CommonMedicationController {

    private final CommonMedicationService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','INSTITUTION_ADMIN','PHARMACIST')")
    public List<CommonMedicationDto.Response> list() {
        return service.list().stream().map(item -> new CommonMedicationDto.Response(
                item.id(), item.name(), item.strength(), item.form(), item.label(), item.dispensingUnit())).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CommonMedicationDto.Response create(@Valid @RequestBody CommonMedicationDto.Request request) {
        var item = service.create(request);
        return new CommonMedicationDto.Response(item.id(), item.name(), item.strength(),
                item.form(), item.label(), item.dispensingUnit());
    }

    @PostMapping("/import")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','PHARMACIST')")
    public CommonMedicationDto.ImportResult importSelected(
            @Valid @RequestBody CommonMedicationDto.ImportRequest request) {
        return service.importIntoInstitution(request.medicationIds());
    }
}
