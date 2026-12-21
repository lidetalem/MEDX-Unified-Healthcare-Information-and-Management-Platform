package com.mednexus.audit;

import com.mednexus.security.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Security trail. Entries are written in their own transaction so a failed request (for example a rejected
 * login) still leaves a record.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String ACCESS_REQUESTED = "ACCESS_REQUESTED";
    public static final String ACCESS_DECIDED = "ACCESS_DECIDED";
    public static final String ACCESS_REVOKED = "ACCESS_REVOKED";
    public static final String SHARED_RECORDS_VIEWED = "SHARED_RECORDS_VIEWED";
    public static final String NETWORK_SEARCH = "NETWORK_SEARCH";
    public static final String PATIENT_LINKED = "PATIENT_LINKED";
    public static final String PORTAL_ACTIVATED = "PORTAL_ACTIVATED";
    public static final String REFERRAL = "REFERRAL";
    public static final String PAYMENT = "PAYMENT";
    public static final String INSTITUTION = "INSTITUTION";

    private final AuditLogRepository repository;

    /** Logs an action done by the currently authenticated user. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String action, String entityType, Long entityId, String details) {
        AuditLog a = new AuditLog();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p) {
            a.setUserId(p.userId());
            a.setUsername(p.username());
            a.setRole(p.role().name());
            a.setInstitutionId(p.institutionId());
        }
        fill(a, action, entityType, entityId, details);
        repository.save(a);
    }

    /** Logs an action by someone who is not (yet) authenticated, such as a login attempt. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAs(String username, String role, Long userId, Long institutionId, String action, String details) {
        AuditLog a = new AuditLog();
        a.setUserId(userId);
        a.setUsername(username == null ? null : (username.length() > 50 ? username.substring(0, 50) : username));
        a.setRole(role);
        a.setInstitutionId(institutionId);
        fill(a, action, null, null, details);
        repository.save(a);
    }

    private void fill(AuditLog a, String action, String entityType, Long entityId, String details) {
        a.setAction(action);
        a.setEntityType(entityType);
        a.setEntityId(entityId);
        a.setDetails(details == null ? null : (details.length() > 300 ? details.substring(0, 299) : details));
        a.setIpAddress(clientIp());
    }

    private String clientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            String fwd = req.getHeader("X-Forwarded-For");
            String ip = (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
            return ip != null && ip.length() > 45 ? ip.substring(0, 45) : ip;
        }
        return null;
    }
}
