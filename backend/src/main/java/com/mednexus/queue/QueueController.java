package com.mednexus.queue;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/queue")
@RequiredArgsConstructor
public class QueueController {

    private static final String VIEW = "hasAnyRole('INSTITUTION_ADMIN','RECEPTIONIST','DOCTOR','NURSE')";
    private static final String RECEPTION = "hasAnyRole('INSTITUTION_ADMIN','RECEPTIONIST')";
    private static final String DOCTOR = "hasRole('DOCTOR')";

    private final QueueService service;

    @GetMapping
    @PreAuthorize(VIEW)
    public List<QueueDto.Response> list(@RequestParam(required = false) Long departmentId,
                                        @RequestParam(required = false) Long doctorId,
                                        @RequestParam(defaultValue = "true") boolean activeOnly) {
        return service.list(departmentId, doctorId, activeOnly);
    }

    @GetMapping("/doctors")
    @PreAuthorize(VIEW)
    public List<QueueDto.DoctorOption> doctors(@RequestParam(required = false) Long departmentId) {
        return service.doctors(departmentId);
    }

    @PostMapping
    @PreAuthorize(RECEPTION)
    @ResponseStatus(HttpStatus.CREATED)
    public QueueDto.Response join(@Valid @RequestBody QueueDto.JoinRequest req) {
        return service.join(req);
    }

    @PutMapping("/{id}/transfer")
    @PreAuthorize(RECEPTION)
    public QueueDto.Response transfer(@PathVariable Long id, @Valid @RequestBody QueueDto.TransferRequest req) {
        return service.transfer(id, req);
    }

    @PatchMapping("/{id}/priority")
    @PreAuthorize(RECEPTION)
    public QueueDto.Response priority(@PathVariable Long id, @Valid @RequestBody QueueDto.PriorityRequest req) {
        return service.setPriority(id, req.priority());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(RECEPTION)
    public QueueDto.Response cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @PostMapping("/{id}/no-show")
    @PreAuthorize("hasAnyRole('INSTITUTION_ADMIN','RECEPTIONIST','DOCTOR')")
    public QueueDto.Response noShow(@PathVariable Long id) {
        return service.noShow(id);
    }

    @PostMapping("/call-next")
    @PreAuthorize(DOCTOR)
    public QueueDto.Response callNext() {
        return service.callNext();
    }

    @PostMapping("/{id}/call")
    @PreAuthorize(DOCTOR)
    public QueueDto.Response call(@PathVariable Long id) {
        return service.call(id);
    }

    @PostMapping("/{id}/start")
    @PreAuthorize(DOCTOR)
    public QueueDto.Response start(@PathVariable Long id) {
        return service.start(id);
    }
}
