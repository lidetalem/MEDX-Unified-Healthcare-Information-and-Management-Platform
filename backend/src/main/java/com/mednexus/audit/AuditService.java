package com.mednexus.audit;

import com.mednexus.common.ApiException;
import com.mednexus.common.PageResponse;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.security.AuthPrincipal;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Africa/Addis_Ababa");

    /** Everything needed to write one audit entry. */
    public record Event(Long institutionId, Long userId, String username, String role,
                        String action, String entityType, Long entityId, Long patientId,
                        String httpMethod, String path, Integer statusCode, String outcome,
                        String ipAddress, String details) {}

    private final AuditWriter writer;
    private final AuditLogRepository repository;
    private final UserRepository userRepository;
    private final InstitutionRepository institutionRepository;
    private final PatientRepository patientRepository;

    // ================================================================ writing

    /** Never throws: a failure to audit must not break the user's request. */
    public void record(Event e) {
        try {
            AuditLog row = new AuditLog();
            row.setInstitutionId(e.institutionId());
            row.setUserId(e.userId());
            row.setUsername(trunc(e.username(), 50));
            row.setRole(trunc(e.role(), 30));
            row.setAction(trunc(e.action(), 40));
            row.setEntityType(trunc(e.entityType(), 30));
            row.setEntityId(e.entityId());
            row.setPatientId(e.patientId());
            row.setHttpMethod(trunc(e.httpMethod(), 10));
            row.setPath(trunc(e.path(), 200));
            row.setStatusCode(e.statusCode());
            row.setOutcome(trunc(e.outcome(), 10));
            row.setIpAddress(trunc(e.ipAddress(), 45));
            row.setDetails(trunc(e.details(), 300));
            row.setCreatedAt(LocalDateTime.now(CLINIC_ZONE).withNano(0));
            writer.write(row);
        } catch (Exception ex) {
            log.error("Could not write audit entry {} {}: {}", e.action(), e.entityType(), ex.getMessage());
        }
    }

    public void loginSuccess(AppUser u) {
        HttpServletRequest req = currentRequest();
        record(new Event(u.getInstitutionId(), u.getId(), u.getUsername(), u.getRole().name(),
                "LOGIN", "AUTH", u.getId(), null, "POST", "/api/v1/auth/login", 200, "SUCCESS",
                clientIp(req), null));
    }

    /** {@code known} is the matching account when the username exists, otherwise null. */
    public void loginFailed(String attemptedUsername, AppUser known, String reason) {
        HttpServletRequest req = currentRequest();
        record(new Event(known == null ? null : known.getInstitutionId(),
                known == null ? null : known.getId(), attemptedUsername,
                known == null ? null : known.getRole().name(),
                "LOGIN", "AUTH", null, null, "POST", "/api/v1/auth/login", 401, "FAILED",
                clientIp(req), reason));
    }

    // ================================================================ reading

    @Transactional(readOnly = true)
    public PageResponse<AuditDto.Entry> list(Long institutionFilter, String username, String action,
                                             String entityType, String outcome, Long patientId,
                                             LocalDate from, LocalDate to, int page, int size) {
        AuthPrincipal p = CurrentUser.get();
        Long scope = scopeOf(p, institutionFilter);
        String userPattern = (username == null || username.isBlank()) ? null
                : "%" + username.trim().toLowerCase() + "%";

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (scope != null) ps.add(cb.equal(root.get("institutionId"), scope));
            if (userPattern != null) ps.add(cb.like(cb.lower(root.<String>get("username")), userPattern));
            if (notBlank(action)) ps.add(cb.equal(root.get("action"), action));
            if (notBlank(entityType)) ps.add(cb.equal(root.get("entityType"), entityType));
            if (notBlank(outcome)) ps.add(cb.equal(root.get("outcome"), outcome));
            if (patientId != null) ps.add(cb.equal(root.get("patientId"), patientId));
            if (from != null) {
                ps.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("createdAt"), from.atStartOfDay()));
            }
            if (to != null) {
                ps.add(cb.lessThan(root.<LocalDateTime>get("createdAt"), to.plusDays(1).atStartOfDay()));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };

        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Page<AuditLog> result = repository.findAll(spec, PageRequest.of(page, size, sort));
        return new PageResponse<>(toEntries(result.getContent(), p), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AuditDto.Summary summary(Long institutionFilter) {
        AuthPrincipal p = CurrentUser.get();
        Long scope = scopeOf(p, institutionFilter);
        LocalDateTime since = LocalDateTime.now(CLINIC_ZONE).minusHours(24);
        return new AuditDto.Summary(
                count(scope, since, null, null, null),
                count(scope, since, "LOGIN", null, "FAILED"),
                count(scope, since, null, null, "DENIED"),
                count(scope, since, "VIEW", "PATIENT", null));
    }

    // ================================================================ helpers

    /** An Institution Admin is always limited to their own institution. The Super Admin may choose. */
    private Long scopeOf(AuthPrincipal p, Long requested) {
        if (p.role() == Role.INSTITUTION_ADMIN) {
            if (p.institutionId() == null) {
                throw new ApiException(HttpStatus.FORBIDDEN, "This action requires an institution account");
            }
            return p.institutionId();
        }
        return requested;
    }

    private long count(Long scope, LocalDateTime since, String action, String entityType, String outcome) {
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (scope != null) ps.add(cb.equal(root.get("institutionId"), scope));
            ps.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("createdAt"), since));
            if (action != null) ps.add(cb.equal(root.get("action"), action));
            if (entityType != null) ps.add(cb.equal(root.get("entityType"), entityType));
            if (outcome != null) ps.add(cb.equal(root.get("outcome"), outcome));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return repository.count(spec);
    }

    private List<AuditDto.Entry> toEntries(List<AuditLog> rows, AuthPrincipal viewer) {
        if (rows.isEmpty()) return List.of();

        Map<Long, AppUser> users = userRepository
                .findAllById(rows.stream().map(AuditLog::getUserId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<Long, Institution> institutions = institutionRepository
                .findAllById(rows.stream().map(AuditLog::getInstitutionId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Institution::getId, Function.identity()));

        // Patient names are shown only to the Institution Admin, never to the Super Admin
        Map<Long, Patient> patients = viewer.role() == Role.INSTITUTION_ADMIN
                ? patientRepository
                    .findAllById(rows.stream().map(AuditLog::getPatientId).filter(Objects::nonNull).collect(Collectors.toSet()))
                    .stream().filter(pt -> Objects.equals(pt.getInstitutionId(), viewer.institutionId()))
                    .collect(Collectors.toMap(Patient::getId, Function.identity()))
                : Map.of();

        return rows.stream().map(r -> {
            AppUser u = r.getUserId() == null ? null : users.get(r.getUserId());
            Institution inst = r.getInstitutionId() == null ? null : institutions.get(r.getInstitutionId());
            Patient pt = r.getPatientId() == null ? null : patients.get(r.getPatientId());
            return new AuditDto.Entry(r.getId(), r.getCreatedAt(), r.getInstitutionId(),
                    inst == null ? null : inst.getName(), r.getUserId(), r.getUsername(),
                    u == null ? null : u.getFullName(), r.getRole(), r.getAction(), r.getEntityType(),
                    r.getEntityId(), r.getPatientId(),
                    pt == null ? null : pt.getFirstName() + " " + pt.getLastName(),
                    pt == null ? null : pt.getMrn(), r.getHttpMethod(), r.getPath(), r.getStatusCode(),
                    r.getOutcome(), r.getIpAddress(), r.getDetails());
        }).toList();
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private String trunc(String s, int max) {
        return s == null ? null : (s.length() > max ? s.substring(0, max) : s);
    }

    private HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra.getRequest() : null;
    }

    /** Behind Nginx the real client address arrives in X-Forwarded-For. */
    public static String clientIp(HttpServletRequest request) {
        if (request == null) return null;
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}