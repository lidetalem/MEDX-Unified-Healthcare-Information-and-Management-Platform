package com.mednexus.patient;

import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.network.GlobalPatient;
import com.mednexus.network.GlobalPatientRepository;
import com.mednexus.network.IdentityService;
import com.mednexus.network.NetworkDto;
import com.mednexus.user.UserRepository;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PatientService {

    private final PatientRepository repository;
    private final GlobalPatientRepository globalPatientRepository;
    private final IdentityService identityService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<PatientDto.Response> search(String q, boolean includeInactive, Pageable pageable) {
        Long institutionId = tenantId();
        String pattern = (q == null || q.isBlank()) ? "%" : "%" + q.trim().toLowerCase() + "%";
        // Only the Institution Admin may see deactivated patients
        boolean inactiveAllowed = includeInactive && CurrentUser.get().role() == Role.INSTITUTION_ADMIN;
        return PageResponse.of(repository.search(institutionId, pattern, inactiveAllowed, pageable)
                .map(p -> responseFor(p, null)));
    }

    @Transactional(readOnly = true)
    public PatientDto.Response get(Long id) {
        return responseFor(find(id), null);
    }

    @Transactional
    public PatientDto.Response create(PatientDto.Request req) {
        Long institutionId = tenantId();
        String first = req.firstName().trim();
        String last = req.lastName().trim();
        String phone = req.phone().trim();

        if (repository.existsByInstitutionIdAndPhoneAndDateOfBirthAndFirstNameIgnoreCaseAndLastNameIgnoreCase(
                institutionId, phone, req.dateOfBirth(), first, last)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "A patient with the same name, birth date and phone already exists");
        }

        // Same person already on the network (matched by government ID)? Reuse the identity instead of duplicating it.
        String nationalId = blankToNull(req.nationalId());
        GlobalPatient identity = nationalId == null ? null
                : globalPatientRepository.findByNationalIdIgnoreCase(nationalId).orElse(null);
        NetworkDto.ActivationCodeResponse code = null;
        if (identity != null) {
            if (repository.findByGlobalPatientIdAndInstitutionId(identity.getId(), institutionId).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "A patient with this government ID is already registered here");
            }
            if (!identity.getDateOfBirth().equals(req.dateOfBirth())) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "This government ID belongs to a patient with a different date of birth. Check the details");
            }
        } else {
            identity = identityService.create(first, last, req.gender(), req.dateOfBirth(), phone, nationalId);
            code = identityService.issueActivationCode(identity);
        }

        Patient p = new Patient();
        p.setInstitutionId(institutionId);
        p.setGlobalPatientId(identity.getId());
        p.setMrn(String.format("MRN-%06d", repository.nextMrnNumber(institutionId)));
        apply(p, req, first, last, phone);
        p = repository.save(p);
        return responseFor(p, code);
    }

    @Transactional
    public PatientDto.Response update(Long id, PatientDto.Request req) {
        Patient p = find(id);
        String first = req.firstName().trim();
        String last = req.lastName().trim();
        String phone = req.phone().trim();

        if (repository.existsByInstitutionIdAndPhoneAndDateOfBirthAndFirstNameIgnoreCaseAndLastNameIgnoreCaseAndIdNot(
                p.getInstitutionId(), phone, req.dateOfBirth(), first, last, id)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Another patient with the same name, birth date and phone already exists");
        }
        apply(p, req, first, last, phone);
        return responseFor(repository.save(p), null);
    }

    @Transactional
    public PatientDto.Response setActive(Long id, boolean active) {
        Patient p = find(id);
        p.setActive(active);
        return responseFor(repository.save(p), null);
    }

    @Transactional(readOnly = true)
    public PatientDto.Response responseFor(Patient p) {
        return responseFor(p, null);
    }

    private PatientDto.Response responseFor(Patient p, NetworkDto.ActivationCodeResponse code) {
        GlobalPatient g = globalPatientRepository.findById(p.getGlobalPatientId()).orElse(null);
        boolean portal = userRepository.findByGlobalPatientId(p.getGlobalPatientId()).isPresent();
        return PatientDto.Response.from(p, g == null ? null : g.getGlobalId(), portal,
                code == null ? null : code.activationCode(), code == null ? null : code.expiresAt());
    }

    // ---------- helpers ----------

    /** Loads a patient only if it belongs to the caller's institution (others look like "not found"). */
    private Patient find(Long id) {
        return repository.findByIdAndInstitutionId(id, tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", id));
    }

    private Long tenantId() {
        Long id = CurrentUser.institutionId();
        if (id == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return id;
    }

    private void apply(Patient p, PatientDto.Request r, String first, String last, String phone) {
        p.setFirstName(first);
        p.setLastName(last);
        p.setGender(r.gender());
        p.setDateOfBirth(r.dateOfBirth());
        p.setPhone(phone);
        p.setAddress(blankToNull(r.address()));
        p.setBloodType(blankToNull(r.bloodType()));
        p.setEmergencyContact(blankToNull(r.emergencyContact()));
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}