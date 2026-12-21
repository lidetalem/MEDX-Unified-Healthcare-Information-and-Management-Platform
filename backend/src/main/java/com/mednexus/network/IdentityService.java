package com.mednexus.network;

import com.mednexus.audit.AuditService;
import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.patient.Gender;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Global patient identities: creation, network search, linking to an institution, portal activation. */
@Service
@RequiredArgsConstructor
public class IdentityService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final long CODE_VALID_DAYS = 7;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GlobalPatientRepository repository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    // ------------------------------------------------------------ creation

    @Transactional
    public GlobalPatient create(String first, String last, Gender gender, LocalDate dob, String phone,
                                String nationalId) {
        GlobalPatient g = new GlobalPatient();
        g.setGlobalId(String.format("MNX-%010d", repository.nextSequence()));
        g.setFirstName(first);
        g.setLastName(last);
        g.setGender(gender);
        g.setDateOfBirth(dob);
        g.setPhone(phone);
        g.setNationalId(nationalId);
        return repository.save(g);
    }

    /** Creates a new one-time code the patient uses to open their personal account. Returns the plain code once. */
    @Transactional
    public NetworkDto.ActivationCodeResponse issueActivationCode(GlobalPatient g) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        String code = sb.toString();
        g.setActivationCodeHash(passwordEncoder.encode(code));
        g.setActivationExpiresAt(LocalDateTime.now(CLINIC_ZONE).plusDays(CODE_VALID_DAYS).withNano(0));
        repository.save(g);
        return new NetworkDto.ActivationCodeResponse(code, g.getActivationExpiresAt());
    }

    @Transactional
    public NetworkDto.ActivationCodeResponse reissueCode(Long localPatientId) {
        Patient p = patientRepository.findByIdAndInstitutionId(localPatientId, tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", localPatientId));
        GlobalPatient g = repository.findById(p.getGlobalPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient identity", p.getGlobalPatientId()));
        if (userRepository.findByGlobalPatientId(g.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This patient already has a personal account");
        }
        return issueActivationCode(g);
    }

    // ------------------------------------------------------------ network search and linking

    @Transactional(readOnly = true)
    public List<NetworkDto.IdentityMatch> search(String q, String firstName, String lastName, LocalDate dob) {
        Long iid = tenantId();
        Map<Long, GlobalPatient> found = new LinkedHashMap<>();
        if (q != null && !q.isBlank()) {
            String key = q.trim();
            repository.findByGlobalIdIgnoreCaseOrNationalIdIgnoreCaseOrPhone(key, key, key)
                    .forEach(g -> found.put(g.getId(), g));
        } else if (firstName != null && !firstName.isBlank() && lastName != null && !lastName.isBlank() && dob != null) {
            repository.findByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
                    firstName.trim(), lastName.trim(), dob).forEach(g -> found.put(g.getId(), g));
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Enter a Patient ID, government ID or phone number, or a full name with date of birth");
        }
        List<NetworkDto.IdentityMatch> out = new ArrayList<>();
        for (GlobalPatient g : found.values()) {
            if (out.size() == 10) break;
            List<Patient> records = patientRepository.findByGlobalPatientId(g.getId());
            Patient here = records.stream().filter(p -> p.getInstitutionId().equals(iid)).findFirst().orElse(null);
            out.add(new NetworkDto.IdentityMatch(g.getId(), g.getGlobalId(), g.getFirstName() + " " + g.getLastName(),
                    g.getGender(), g.getDateOfBirth(), mask(g.getPhone()), here != null,
                    here == null ? null : here.getId(),
                    userRepository.findByGlobalPatientId(g.getId()).isPresent(), records.size()));
        }
        auditService.log(AuditService.NETWORK_SEARCH, "GlobalPatient", null, "Network identity search: " + out.size() + " match(es)");
        return out;
    }

    /** Registers an already-known person at the caller's institution (a new local record on the same identity). */
    @Transactional
    public Patient link(Long globalPatientId) {
        Long iid = tenantId();
        GlobalPatient g = repository.findById(globalPatientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient identity", globalPatientId));
        if (patientRepository.findByGlobalPatientIdAndInstitutionId(g.getId(), iid).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This patient is already registered at your institution");
        }
        Patient p = new Patient();
        p.setInstitutionId(iid);
        p.setGlobalPatientId(g.getId());
        p.setMrn(String.format("MRN-%06d", patientRepository.nextMrnNumber(iid)));
        p.setFirstName(g.getFirstName());
        p.setLastName(g.getLastName());
        p.setGender(g.getGender());
        p.setDateOfBirth(g.getDateOfBirth());
        p.setPhone(g.getPhone());
        p = patientRepository.save(p);
        auditService.log(AuditService.PATIENT_LINKED, "Patient", p.getId(), "Linked to " + g.getGlobalId());
        return p;
    }

    // ------------------------------------------------------------ portal activation

    @Transactional
    public AppUser activate(NetworkDto.ActivationRequest req) {
        ApiException invalid = new ApiException(HttpStatus.BAD_REQUEST, "Invalid Patient ID or activation code");
        GlobalPatient g = repository.findByGlobalIdIgnoreCase(req.globalId().trim()).orElseThrow(() -> invalid);
        if (g.getActivationCodeHash() == null || g.getActivationExpiresAt() == null
                || g.getActivationExpiresAt().isBefore(LocalDateTime.now(CLINIC_ZONE))
                || !passwordEncoder.matches(req.activationCode().trim().toUpperCase(), g.getActivationCodeHash())) {
            auditService.logAs(req.username(), Role.PATIENT.name(), null, null, AuditService.LOGIN_FAILED,
                    "Failed portal activation for " + g.getGlobalId());
            throw invalid;
        }
        if (userRepository.findByGlobalPatientId(g.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "This patient already has a personal account");
        }
        String username = req.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setEmail(req.email() == null || req.email().isBlank() ? null : req.email().trim());
        u.setPassword(passwordEncoder.encode(req.password()));
        u.setFullName(g.getFirstName() + " " + g.getLastName());
        u.setRole(Role.PATIENT);
        u.setGlobalPatientId(g.getId());
        u.setActive(true);
        u = userRepository.save(u);

        g.setActivationCodeHash(null);
        g.setActivationExpiresAt(null);
        repository.save(g);
        auditService.logAs(u.getUsername(), Role.PATIENT.name(), u.getId(), null, AuditService.PORTAL_ACTIVATED,
                "Portal account activated for " + g.getGlobalId());
        return u;
    }

    // ------------------------------------------------------------ helpers

    private static String mask(String phone) {
        if (phone == null || phone.length() <= 6) return "***";
        return phone.substring(0, 4) + "***" + phone.substring(phone.length() - 2);
    }

    private Long tenantId() {
        Long id = CurrentUser.institutionId();
        if (id == null) throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        return id;
    }
}
