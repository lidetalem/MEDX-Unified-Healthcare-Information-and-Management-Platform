package com.mednexus.network;

import com.mednexus.audit.AuditService;
import com.mednexus.common.ApiException;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.notification.NotificationService;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Patient-authorised, time-limited access to records created at other institutions. */
@Service
@RequiredArgsConstructor
public class AccessService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    private static final int DEFAULT_HOURS = 24;

    private final AccessRequestRepository repository;
    private final PatientRepository patientRepository;
    private final InstitutionRepository institutionRepository;
    private final UserRepository userRepository;
    private final GlobalPatientRepository globalPatientRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final PatientRecordsAssembler assembler;

    // ================================================================ institution side

    @Transactional
    public NetworkDto.AccessResponse request(NetworkDto.AccessCreateRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Patient local = patientRepository.findByIdAndInstitutionId(req.patientId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", req.patientId()));

        boolean hasOtherRecords = patientRepository.findByGlobalPatientId(local.getGlobalPatientId()).stream()
                .anyMatch(x -> !x.getInstitutionId().equals(iid));
        if (!hasOtherRecords) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "This patient has no records at other institutions on the network");
        }
        if (repository.existsByGlobalPatientIdAndInstitutionIdAndStatus(
                local.getGlobalPatientId(), iid, AccessStatus.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "A request is already waiting for the patient's answer");
        }

        AccessRequest a = new AccessRequest();
        a.setGlobalPatientId(local.getGlobalPatientId());
        a.setInstitutionId(iid);
        a.setRequestedBy(p.userId());
        a.setPurpose(req.purpose().trim());
        a.setScopes(join(new LinkedHashSet<>(req.scopes())));
        a.setDurationHours(req.durationHours() == null ? DEFAULT_HOURS : req.durationHours());
        a.setSource("REQUEST");
        a.setStatus(AccessStatus.PENDING);
        a.setRequestedAt(now());
        a = repository.save(a);

        String inst = institutionName(iid);
        notificationService.notifyPatient(local.getGlobalPatientId(), "ACCESS_REQUEST",
                "Access request from " + inst,
                inst + " asks to view your medical records for: " + a.getPurpose()
                        + ". Open MedNexus to approve or reject.", "/my/access");
        auditService.log(AuditService.ACCESS_REQUESTED, "AccessRequest", a.getId(),
                "Requested " + a.getScopes() + " for patient " + local.getMrn());
        return toResponses(List.of(a)).get(0);
    }

    @Transactional(readOnly = true)
    public List<NetworkDto.AccessResponse> forInstitution() {
        Long iid = tenantId(CurrentUser.get());
        return toResponses(repository.findByInstitutionIdOrderByRequestedAtDescIdDesc(iid));
    }

    /** Records held by other institutions, limited to what the patient currently allows. */
    @Transactional
    public NetworkDto.RecordsResponse sharedRecords(Long localPatientId) {
        Long iid = tenantId(CurrentUser.get());
        Patient local = patientRepository.findByIdAndInstitutionId(localPatientId, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", localPatientId));
        Set<AccessScope> scopes = activeScopes(local.getGlobalPatientId(), iid);
        if (scopes.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "The patient has not approved access to records from other institutions");
        }
        List<Long> otherIds = patientRepository.findByGlobalPatientId(local.getGlobalPatientId()).stream()
                .filter(x -> !x.getInstitutionId().equals(iid)).map(Patient::getId).toList();
        auditService.log(AuditService.SHARED_RECORDS_VIEWED, "Patient", local.getId(),
                "Viewed shared records of " + local.getMrn() + " (" + join(scopes) + ")");
        return assembler.assemble(otherIds, scopes, false);
    }

    /** Created by an accepted referral so the receiving institution can read what the referral includes. */
    @Transactional
    public void grantFromReferral(Long globalPatientId, Long toInstitutionId, Long requestedBy, String purpose,
                                  Set<AccessScope> scopes, Long referralId, int hours) {
        if (scopes.isEmpty()) return;
        AccessRequest a = new AccessRequest();
        a.setGlobalPatientId(globalPatientId);
        a.setInstitutionId(toInstitutionId);
        a.setRequestedBy(requestedBy);
        a.setPurpose(purpose);
        a.setScopes(join(scopes));
        a.setDurationHours(hours);
        a.setSource("REFERRAL");
        a.setReferralId(referralId);
        a.setStatus(AccessStatus.APPROVED);
        LocalDateTime n = now();
        a.setRequestedAt(n);
        a.setDecidedAt(n);
        a.setExpiresAt(n.plusHours(hours));
        repository.save(a);
    }

    public Set<AccessScope> activeScopes(Long globalPatientId, Long institutionId) {
        Set<AccessScope> out = EnumSet.noneOf(AccessScope.class);
        for (AccessRequest a : repository.findByGlobalPatientIdAndInstitutionIdAndStatusAndExpiresAtAfter(
                globalPatientId, institutionId, AccessStatus.APPROVED, now())) {
            out.addAll(parse(a.getScopes()));
        }
        return out;
    }

    // ================================================================ patient side

    @Transactional(readOnly = true)
    public List<NetworkDto.AccessResponse> forPatient() {
        Long gid = currentGlobalPatientId();
        return toResponses(repository.findByGlobalPatientIdOrderByRequestedAtDescIdDesc(gid));
    }

    @Transactional
    public NetworkDto.AccessResponse approve(Long id) {
        AccessRequest a = ownRequest(id);
        if (a.getStatus() != AccessStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This request has already been answered");
        }
        LocalDateTime n = now();
        a.setStatus(AccessStatus.APPROVED);
        a.setDecidedAt(n);
        a.setExpiresAt(n.plusHours(a.getDurationHours()));
        repository.save(a);
        notificationService.notifyUser(a.getRequestedBy(), "ACCESS_DECISION", "Access approved",
                "The patient approved your request for records. Access is valid until " + a.getExpiresAt() + ".",
                "/patients");
        auditService.log(AuditService.ACCESS_DECIDED, "AccessRequest", a.getId(), "Approved");
        return toResponses(List.of(a)).get(0);
    }

    @Transactional
    public NetworkDto.AccessResponse reject(Long id) {
        AccessRequest a = ownRequest(id);
        if (a.getStatus() != AccessStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This request has already been answered");
        }
        a.setStatus(AccessStatus.REJECTED);
        a.setDecidedAt(now());
        repository.save(a);
        notificationService.notifyUser(a.getRequestedBy(), "ACCESS_DECISION", "Access rejected",
                "The patient rejected your request for records.", "/patients");
        auditService.log(AuditService.ACCESS_DECIDED, "AccessRequest", a.getId(), "Rejected");
        return toResponses(List.of(a)).get(0);
    }

    @Transactional
    public NetworkDto.AccessResponse revoke(Long id) {
        AccessRequest a = ownRequest(id);
        boolean live = a.getStatus() == AccessStatus.APPROVED && a.getExpiresAt() != null
                && a.getExpiresAt().isAfter(now());
        if (!live) {
            throw new ApiException(HttpStatus.CONFLICT, "Only active access can be revoked");
        }
        a.setStatus(AccessStatus.REVOKED);
        a.setRevokedAt(now());
        repository.save(a);
        notificationService.notifyUser(a.getRequestedBy(), "ACCESS_DECISION", "Access revoked",
                "The patient revoked your access to their records.", "/patients");
        auditService.log(AuditService.ACCESS_REVOKED, "AccessRequest", a.getId(), "Revoked by patient");
        return toResponses(List.of(a)).get(0);
    }

    // ================================================================ helpers

    private AccessRequest ownRequest(Long id) {
        return repository.findByIdAndGlobalPatientId(id, currentGlobalPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Access request", id));
    }

    public Long currentGlobalPatientId() {
        AppUser u = userRepository.findById(CurrentUser.get().userId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
        if (u.getGlobalPatientId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action is for patient accounts");
        }
        return u.getGlobalPatientId();
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CLINIC_ZONE).withNano(0);
    }

    private String institutionName(Long id) {
        return institutionRepository.findById(id).map(Institution::getName).orElse("An institution");
    }

    static String join(Set<AccessScope> scopes) {
        return scopes.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    static List<AccessScope> parse(String scopes) {
        if (scopes == null || scopes.isBlank()) return List.of();
        return Arrays.stream(scopes.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(AccessScope::valueOf).toList();
    }

    private List<NetworkDto.AccessResponse> toResponses(List<AccessRequest> list) {
        if (list.isEmpty()) return List.of();
        Map<Long, String> institutions = institutionRepository
                .findAllById(list.stream().map(AccessRequest::getInstitutionId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Institution::getId, Institution::getName));
        Map<Long, AppUser> users = userRepository
                .findAllById(list.stream().map(AccessRequest::getRequestedBy).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<Long, GlobalPatient> globals = globalPatientRepository
                .findAllById(list.stream().map(AccessRequest::getGlobalPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(GlobalPatient::getId, Function.identity()));
        LocalDateTime n = now();

        return list.stream().map(a -> {
            GlobalPatient g = globals.get(a.getGlobalPatientId());
            Patient local = patientRepository
                    .findByGlobalPatientIdAndInstitutionId(a.getGlobalPatientId(), a.getInstitutionId()).orElse(null);
            AccessStatus status = a.getStatus();
            if (status == AccessStatus.APPROVED && a.getExpiresAt() != null && !a.getExpiresAt().isAfter(n)) {
                status = AccessStatus.EXPIRED;
            }
            return new NetworkDto.AccessResponse(a.getId(),
                    local == null ? null : local.getId(),
                    g == null ? null : g.getFirstName() + " " + g.getLastName(),
                    local == null ? null : local.getMrn(),
                    g == null ? null : g.getGlobalId(),
                    a.getInstitutionId(), institutions.get(a.getInstitutionId()),
                    users.containsKey(a.getRequestedBy()) ? users.get(a.getRequestedBy()).getFullName() : null,
                    a.getPurpose(), parse(a.getScopes()), a.getDurationHours(), a.getSource(), status,
                    a.getRequestedAt(), a.getDecidedAt(), a.getExpiresAt());
        }).toList();
    }
}
