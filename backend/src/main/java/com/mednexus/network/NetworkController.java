package com.mednexus.network;

import com.mednexus.patient.PatientDto;
import com.mednexus.patient.PatientService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Staff-side endpoints of the cross-hospital network. */
@RestController
@RequestMapping("/api/v1/network")
@RequiredArgsConstructor
public class NetworkController {

    private static final String REGISTRAR = "hasAnyRole('INSTITUTION_ADMIN','RECEPTIONIST')";
    private static final String REQUESTER = "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE','RECEPTIONIST')";
    private static final String CLINICAL = "hasAnyRole('INSTITUTION_ADMIN','DOCTOR','NURSE')";

    private final IdentityService identityService;
    private final AccessService accessService;
    private final PatientService patientService;

    @GetMapping("/search")
    @PreAuthorize(REGISTRAR)
    public List<NetworkDto.IdentityMatch> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateOfBirth) {
        return identityService.search(q, firstName, lastName, dateOfBirth);
    }

    @PostMapping("/link")
    @PreAuthorize(REGISTRAR)
    @ResponseStatus(HttpStatus.CREATED)
    public PatientDto.Response link(@Valid @RequestBody NetworkDto.LinkRequest req) {
        return patientService.responseFor(identityService.link(req.globalPatientId()));
    }

    @PostMapping("/patients/{patientId}/portal-code")
    @PreAuthorize(REGISTRAR)
    public NetworkDto.ActivationCodeResponse portalCode(@PathVariable Long patientId) {
        return identityService.reissueCode(patientId);
    }

    @PostMapping("/access-requests")
    @PreAuthorize(REQUESTER)
    @ResponseStatus(HttpStatus.CREATED)
    public NetworkDto.AccessResponse requestAccess(@Valid @RequestBody NetworkDto.AccessCreateRequest req) {
        return accessService.request(req);
    }

    @GetMapping("/access-requests")
    @PreAuthorize(REQUESTER)
    public List<NetworkDto.AccessResponse> accessRequests() {
        return accessService.forInstitution();
    }

    @GetMapping("/patients/{patientId}/shared-records")
    @PreAuthorize(CLINICAL)
    public NetworkDto.RecordsResponse sharedRecords(@PathVariable Long patientId) {
        return accessService.sharedRecords(patientId);
    }
}
