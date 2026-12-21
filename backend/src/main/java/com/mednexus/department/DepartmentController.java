package com.mednexus.department;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private static final String VIEW =
            "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE','RECEPTIONIST','LAB_TECHNICIAN','RADIOLOGY_TECHNICIAN','RADIOLOGIST','PHARMACIST','CASHIER')";
    private static final String ADMIN = "hasRole('INSTITUTION_ADMIN')";

    private final DepartmentService service;

    @GetMapping
    @PreAuthorize(VIEW)
    public List<DepartmentDto.Response> list(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return service.list(includeInactive);
    }

    @PostMapping
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentDto.Response create(@Valid @RequestBody DepartmentDto.Request req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize(ADMIN)
    public DepartmentDto.Response update(@PathVariable Long id, @Valid @RequestBody DepartmentDto.Request req) {
        return service.update(id, req);
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize(ADMIN)
    public DepartmentDto.Response setActive(@PathVariable Long id, @RequestParam boolean value) {
        return service.setActive(id, value);
    }
}
