package com.mednexus.radiology;

import com.mednexus.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/radiology")
@RequiredArgsConstructor
public class RadiologyController {

    private static final String VIEW =
            "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE','RADIOLOGY_TECHNICIAN','RADIOLOGIST')";
    private static final String MANAGE_CATALOG = "hasAnyRole('INSTITUTION_ADMIN','RADIOLOGY_TECHNICIAN','RADIOLOGIST')";
    private static final String TECH = "hasRole('RADIOLOGY_TECHNICIAN')";
    private static final String CANCEL = "hasAnyRole('DOCTOR','RADIOLOGY_TECHNICIAN','RADIOLOGIST')";

    private final RadiologyService service;

    // ---------- catalog ----------

    @GetMapping("/exams")
    @PreAuthorize(VIEW)
    public List<RadiologyDto.ExamResponse> exams(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return service.listExams(includeInactive);
    }

    @PostMapping("/exams")
    @PreAuthorize(MANAGE_CATALOG)
    @ResponseStatus(HttpStatus.CREATED)
    public RadiologyDto.ExamResponse createExam(@Valid @RequestBody RadiologyDto.ExamRequest req) {
        return service.createExam(req);
    }

    @PutMapping("/exams/{id}")
    @PreAuthorize(MANAGE_CATALOG)
    public RadiologyDto.ExamResponse updateExam(@PathVariable Long id, @Valid @RequestBody RadiologyDto.ExamRequest req) {
        return service.updateExam(id, req);
    }

    @PatchMapping("/exams/{id}/active")
    @PreAuthorize(MANAGE_CATALOG)
    public RadiologyDto.ExamResponse setExamActive(@PathVariable Long id, @RequestParam boolean value) {
        return service.setExamActive(id, value);
    }

    @PostMapping("/exams/seed-defaults")
    @PreAuthorize(MANAGE_CATALOG)
    public Map<String, Integer> seedDefaults() {
        return service.seedDefaults();
    }

    // ---------- orders ----------

    @GetMapping("/orders")
    @PreAuthorize(VIEW)
    public PageResponse<RadiologyDto.OrderResponse> orders(
            @RequestParam(required = false) Long encounterId,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) RadiologyStatus status,
            @RequestParam(defaultValue = "false") boolean pending,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size) {
        return service.list(encounterId, patientId, status, pending,
                Math.max(page, 0), Math.min(Math.max(size, 1), 50));
    }

    @GetMapping("/orders/{id}")
    @PreAuthorize(VIEW)
    public RadiologyDto.OrderResponse order(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/orders")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public RadiologyDto.OrderResponse create(@Valid @RequestBody RadiologyDto.OrderRequest req) {
        return service.create(req);
    }

    @PostMapping("/orders/{id}/schedule")
    @PreAuthorize(TECH)
    public RadiologyDto.OrderResponse schedule(@PathVariable Long id, @Valid @RequestBody RadiologyDto.ScheduleRequest req) {
        return service.schedule(id, req);
    }

    @PostMapping("/orders/{id}/perform")
    @PreAuthorize(TECH)
    public RadiologyDto.OrderResponse perform(@PathVariable Long id, @Valid @RequestBody RadiologyDto.PerformRequest req) {
        return service.perform(id, req);
    }

    @PostMapping("/orders/{id}/report")
    @PreAuthorize("hasRole('RADIOLOGIST')")
    public RadiologyDto.OrderResponse report(@PathVariable Long id, @Valid @RequestBody RadiologyDto.ReportRequest req) {
        return service.report(id, req);
    }

    @PostMapping("/orders/{id}/cancel")
    @PreAuthorize(CANCEL)
    public RadiologyDto.OrderResponse cancel(@PathVariable Long id, @Valid @RequestBody RadiologyDto.CancelRequest req) {
        return service.cancel(id, req.reason());
    }
}
