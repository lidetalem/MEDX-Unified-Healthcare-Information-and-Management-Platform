package com.mednexus.referral;

import com.mednexus.audit.AuditService;
import com.mednexus.clinical.Encounter;
import com.mednexus.clinical.EncounterRepository;
import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.department.Department;
import com.mednexus.department.DepartmentRepository;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.institution.InstitutionStatus;
import com.mednexus.laboratory.LabPriority;
import com.mednexus.network.AccessScope;
import com.mednexus.network.AccessService;
import com.mednexus.network.IdentityService;
import com.mednexus.notification.NotificationService;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mednexus.referral.ReferralStatus.*;

@Service
@RequiredArgsConstructor
public class ReferralService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");
    /** How long a receiving institution can read the shared records after accepting. */
    private static final int REFERRAL_ACCESS_HOURS = 30 * 24;

    private final ReferralRepository repository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final InstitutionRepository institutionRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final IdentityService identityService;
    private final AccessService accessService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    // ================================================================ queries

    @Transactional(readOnly = true)
    public List<ReferralDto.InstitutionOption> institutions() {
        Long iid = tenantId(CurrentUser.get());
        return institutionRepository.findByStatusAndActiveTrueOrderByNameAsc(InstitutionStatus.APPROVED).stream()
                .filter(i -> !i.getId().equals(iid))
                .map(i -> new ReferralDto.InstitutionOption(i.getId(), i.getName(), i.getType(), i.getCity()))
                .toList();
    }

    /** direction: OUTGOING (sent by us), INCOMING (sent to us or to one of our departments), or null for both. */
    @Transactional(readOnly = true)
    public PageResponse<ReferralDto.Response> list(String direction, ReferralStatus status, Long patientId,
                                                   int page, int size) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Specification<Referral> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            Predicate outgoing = cb.equal(root.get("institutionId"), iid);
            Predicate incoming = cb.or(cb.equal(root.get("toInstitutionId"), iid),
                    cb.and(cb.equal(root.get("institutionId"), iid), cb.isNull(root.get("toInstitutionId"))));
            if ("OUTGOING".equalsIgnoreCase(direction)) ps.add(outgoing);
            else if ("INCOMING".equalsIgnoreCase(direction)) ps.add(incoming);
            else ps.add(cb.or(outgoing, incoming));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (patientId != null) ps.add(cb.equal(root.get("patientId"), patientId));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = repository.findAll(spec, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        return new PageResponse<>(toResponses(result.getContent(), iid), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    // ================================================================ commands

    @Transactional
    public ReferralDto.Response create(ReferralDto.CreateRequest req) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Encounter enc = encounterRepository.findByIdAndInstitutionId(req.encounterId(), iid)
                .orElseThrow(() -> new ResourceNotFoundException("Consultation", req.encounterId()));
        if (!enc.getDoctorId().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the assigned doctor can refer this patient");
        }
        Patient patient = patientRepository.findById(enc.getPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", enc.getPatientId()));

        boolean external = req.toInstitutionId() != null && !req.toInstitutionId().equals(iid);
        Long targetInstitution = external ? req.toInstitutionId() : iid;
        if (external) {
            Institution target = institutionRepository.findById(targetInstitution)
                    .orElseThrow(() -> new ResourceNotFoundException("Institution", targetInstitution));
            if (!target.isActive() || target.getStatus() != InstitutionStatus.APPROVED) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "The selected institution is not available");
            }
        } else if (req.toDepartmentId() == null && req.toDoctorId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a department or a doctor to refer to");
        }
        if (req.toDepartmentId() != null) {
            departmentRepository.findByIdAndInstitutionId(req.toDepartmentId(), targetInstitution)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Department not found"));
        }
        if (req.toDoctorId() != null) {
            userRepository.findById(req.toDoctorId())
                    .filter(u -> targetInstitution.equals(u.getInstitutionId()) && u.getRole() == Role.DOCTOR && u.isActive())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Doctor not found"));
            if (req.toDoctorId().equals(p.userId()) && !external) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot refer a patient to yourself");
            }
        }

        Referral r = new Referral();
        r.setInstitutionId(iid);
        r.setEncounterId(enc.getId());
        r.setPatientId(patient.getId());
        r.setGlobalPatientId(patient.getGlobalPatientId());
        r.setToInstitutionId(external ? targetInstitution : null);
        r.setToDepartmentId(req.toDepartmentId());
        r.setToDoctorId(req.toDoctorId());
        r.setSpecialty(blankToNull(req.specialty()));
        r.setReason(req.reason().trim());
        Set<AccessScope> scopes = req.attachments() == null || req.attachments().isEmpty()
                ? EnumSet.noneOf(AccessScope.class) : EnumSet.copyOf(req.attachments());
        r.setAttachments(scopes.isEmpty() ? null
                : scopes.stream().map(Enum::name).collect(Collectors.joining(",")));
        r.setUrgency(req.urgency() == null ? LabPriority.ROUTINE : req.urgency());
        r.setStatus(PENDING);
        r.setReferredBy(p.userId());
        r = repository.save(r);

        String who = patient.getFirstName() + " " + patient.getLastName();
        String title = "New referral" + (r.getUrgency() == LabPriority.URGENT ? " (URGENT)" : "");
        if (external) {
            notificationService.notifyRoles(targetInstitution, List.of(Role.DOCTOR, Role.RECEPTIONIST, Role.INSTITUTION_ADMIN),
                    "REFERRAL", title, who + ": " + r.getReason(), "/referrals");
        } else if (r.getToDoctorId() != null) {
            notificationService.notifyUser(r.getToDoctorId(), "REFERRAL", title, who + ": " + r.getReason(), "/referrals");
        } else {
            notificationService.notifyRoles(iid, List.of(Role.DOCTOR), "REFERRAL", title, who + ": " + r.getReason(), "/referrals");
        }
        auditService.log(AuditService.REFERRAL, "Referral", r.getId(), "Created for patient " + patient.getMrn());
        return toResponses(List.of(r), iid).get(0);
    }

    @Transactional
    public ReferralDto.Response accept(Long id, String note) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Referral r = findIncoming(id, iid);
        requirePending(r);

        boolean external = r.getToInstitutionId() != null;
        if (external) {
            // the receiving institution gets its own record on the same global identity
            if (patientRepository.findByGlobalPatientIdAndInstitutionId(r.getGlobalPatientId(), iid).isEmpty()) {
                identityService.link(r.getGlobalPatientId());
            }
            Set<AccessScope> scopes = scopesOf(r);
            accessService.grantFromReferral(r.getGlobalPatientId(), iid, r.getReferredBy(),
                    "Referral #" + r.getId(), scopes, r.getId(), REFERRAL_ACCESS_HOURS);
        }
        r.setStatus(ACCEPTED);
        respond(r, p, note);
        r = repository.save(r);

        Patient origin = patientRepository.findById(r.getPatientId()).orElse(null);
        notificationService.notifyUser(r.getReferredBy(), "REFERRAL", "Referral accepted",
                (origin == null ? "Your referral" : origin.getFirstName() + " " + origin.getLastName())
                        + " was accepted.", "/referrals");
        if (origin != null) {
            notificationService.notifyPatient(origin.getGlobalPatientId(), "REFERRAL", "Your referral was accepted",
                    "You have been accepted for further care. Please follow the instructions of your doctor.", "/my");
        }
        auditService.log(AuditService.REFERRAL, "Referral", r.getId(), "Accepted");
        return toResponses(List.of(r), iid).get(0);
    }

    @Transactional
    public ReferralDto.Response reject(Long id, String note) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Referral r = findIncoming(id, iid);
        requirePending(r);
        r.setStatus(REJECTED);
        respond(r, p, note);
        r = repository.save(r);
        notificationService.notifyUser(r.getReferredBy(), "REFERRAL", "Referral rejected",
                note == null || note.isBlank() ? "The receiving side could not accept the referral." : note.trim(),
                "/referrals");
        auditService.log(AuditService.REFERRAL, "Referral", r.getId(), "Rejected");
        return toResponses(List.of(r), iid).get(0);
    }

    @Transactional
    public ReferralDto.Response complete(Long id, String note) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Referral r = findIncoming(id, iid);
        if (r.getStatus() != ACCEPTED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only accepted referrals can be completed");
        }
        r.setStatus(COMPLETED);
        respond(r, p, note);
        r = repository.save(r);
        notificationService.notifyUser(r.getReferredBy(), "REFERRAL", "Referral completed",
                "The patient has been seen by the receiving side.", "/referrals");
        return toResponses(List.of(r), iid).get(0);
    }

    @Transactional
    public ReferralDto.Response cancel(Long id) {
        AuthPrincipal p = CurrentUser.get();
        Long iid = tenantId(p);
        Referral r = repository.findByIdAndInstitutionId(id, iid)
                .orElseThrow(() -> new ResourceNotFoundException("Referral", id));
        if (!r.getReferredBy().equals(p.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the referring doctor can cancel this referral");
        }
        requirePending(r);
        r.setStatus(CANCELLED);
        return toResponses(List.of(repository.save(r)), iid).get(0);
    }

    // ================================================================ helpers

    /** A referral addressed to the caller: an external one sent to their institution or an internal one. */
    private Referral findIncoming(Long id, Long iid) {
        Referral r = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Referral", id));
        boolean external = iid.equals(r.getToInstitutionId());
        boolean internal = r.getToInstitutionId() == null && iid.equals(r.getInstitutionId());
        if (!external && !internal) throw new ResourceNotFoundException("Referral", id);
        if (internal && r.getToDoctorId() != null && !r.getToDoctorId().equals(CurrentUser.get().userId())
                && CurrentUser.get().role() == Role.DOCTOR) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This referral is addressed to another doctor");
        }
        return r;
    }

    private void requirePending(Referral r) {
        if (r.getStatus() != PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This referral has already been answered");
        }
    }

    private void respond(Referral r, AuthPrincipal p, String note) {
        r.setResponseNote(blankToNull(note));
        r.setRespondedBy(p.userId());
        r.setRespondedAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
    }

    private Set<AccessScope> scopesOf(Referral r) {
        Set<AccessScope> out = EnumSet.noneOf(AccessScope.class);
        if (r.getAttachments() != null && !r.getAttachments().isBlank()) {
            for (String s : r.getAttachments().split(",")) out.add(AccessScope.valueOf(s.trim()));
        }
        return out;
    }

    private Long tenantId(AuthPrincipal p) {
        if (p.institutionId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
        }
        return p.institutionId();
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private List<ReferralDto.Response> toResponses(List<Referral> list, Long viewerInstitutionId) {
        if (list.isEmpty()) return List.of();
        Set<Long> institutionIds = new HashSet<>();
        Set<Long> userIds = new HashSet<>();
        Set<Long> deptIds = new HashSet<>();
        for (Referral r : list) {
            institutionIds.add(r.getInstitutionId());
            if (r.getToInstitutionId() != null) institutionIds.add(r.getToInstitutionId());
            userIds.add(r.getReferredBy());
            if (r.getRespondedBy() != null) userIds.add(r.getRespondedBy());
            if (r.getToDoctorId() != null) userIds.add(r.getToDoctorId());
            if (r.getToDepartmentId() != null) deptIds.add(r.getToDepartmentId());
        }
        Map<Long, String> institutions = institutionRepository.findAllById(institutionIds).stream()
                .collect(Collectors.toMap(Institution::getId, Institution::getName));
        Map<Long, String> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
        Map<Long, String> depts = departmentRepository.findAllById(deptIds).stream()
                .collect(Collectors.toMap(Department::getId, Department::getName));
        Map<Long, Patient> patients = patientRepository
                .findAllById(list.stream().map(Referral::getPatientId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));

        return list.stream().map(r -> {
            Patient pt = patients.get(r.getPatientId());
            boolean sentByUs = r.getInstitutionId().equals(viewerInstitutionId) && r.getToInstitutionId() != null;
            String direction = sentByUs ? "OUTGOING" : "INCOMING";
            // Only the sender's own staff see the sender's patient details; the receiver sees the identity it was sent
            Long localPatientId = null;
            if (!sentByUs) {
                localPatientId = patientRepository
                        .findByGlobalPatientIdAndInstitutionId(r.getGlobalPatientId(), viewerInstitutionId)
                        .map(Patient::getId).orElse(null);
            } else if (pt != null) {
                localPatientId = pt.getId();
            }
            List<AccessScope> scopes = scopesOf(r).stream().sorted().toList();
            String fromName = institutions.get(r.getInstitutionId());
            String toName = r.getToInstitutionId() == null ? fromName : institutions.get(r.getToInstitutionId());
            return new ReferralDto.Response(r.getId(), direction, r.getEncounterId(),
                    r.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    sentByUs || r.getToInstitutionId() == null ? (pt == null ? null : pt.getMrn()) : null,
                    localPatientId, fromName, toName,
                    r.getToDepartmentId() == null ? null : depts.get(r.getToDepartmentId()),
                    r.getToDoctorId() == null ? null : users.get(r.getToDoctorId()),
                    r.getSpecialty(), r.getReason(), scopes, r.getUrgency(), r.getStatus(),
                    users.get(r.getReferredBy()), r.getResponseNote(),
                    r.getRespondedBy() == null ? null : users.get(r.getRespondedBy()),
                    r.getCreatedAt(), r.getRespondedAt());
        }).toList();
    }
}
