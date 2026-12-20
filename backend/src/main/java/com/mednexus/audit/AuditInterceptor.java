package com.mednexus.audit;

import com.mednexus.security.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static java.util.Map.entry;

/**
 * Records mutations, views of sensitive records and denied attempts of every authenticated API call.
 * Runs after the request, so the outcome (HTTP status) is known.
 */
@Component
@RequiredArgsConstructor
public class AuditInterceptor implements HandlerInterceptor {

    /** Request path prefix to entity type. The first matching prefix wins. */
    private static final Map<String, String> ENTITY_PREFIXES = new LinkedHashMap<>();

    static {
        ENTITY_PREFIXES.put("/api/v1/lab/orders", "LAB_ORDER");
        ENTITY_PREFIXES.put("/api/v1/lab/tests", "LAB_TEST");
        ENTITY_PREFIXES.put("/api/v1/pharmacy/medications", "MEDICATION");
        ENTITY_PREFIXES.put("/api/v1/pharmacy/batches", "STOCK_BATCH");
        ENTITY_PREFIXES.put("/api/v1/billing/invoices", "INVOICE");
        ENTITY_PREFIXES.put("/api/v1/billing/services", "SERVICE");
        ENTITY_PREFIXES.put("/api/v1/patients", "PATIENT");
        ENTITY_PREFIXES.put("/api/v1/appointments", "APPOINTMENT");
        ENTITY_PREFIXES.put("/api/v1/encounters", "ENCOUNTER");
        ENTITY_PREFIXES.put("/api/v1/prescriptions", "PRESCRIPTION");
        ENTITY_PREFIXES.put("/api/v1/users", "USER");
        ENTITY_PREFIXES.put("/api/v1/institutions", "INSTITUTION");
        ENTITY_PREFIXES.put("/api/v1/auth", "AUTH");
        ENTITY_PREFIXES.put("/api/v1/audit", "AUDIT_LOG");
    }

    /** Reading one of these records is itself an auditable event. */
    private static final Set<String> SENSITIVE_VIEW =
            Set.of("PATIENT", "ENCOUNTER", "APPOINTMENT", "LAB_ORDER", "PRESCRIPTION", "INVOICE");

    private static final Map<String, String> ACTION_NAMES = Map.ofEntries(
            entry("dispense", "DISPENSE"),
            entry("complete", "COMPLETE"),
            entry("cancel", "CANCEL"),
            entry("collect", "COLLECT_SAMPLE"),
            entry("result", "ENTER_RESULT"),
            entry("vitals", "RECORD_VITALS"),
            entry("payments", "RECORD_PAYMENT"),
            entry("void", "VOID"),
            entry("sync", "REFRESH_CHARGES"),
            entry("write-off", "WRITE_OFF"),
            entry("active", "SET_ACTIVE"),
            entry("password", "RESET_PASSWORD"),
            entry("change-password", "CHANGE_PASSWORD"),
            entry("status", "CHANGE_STATUS"),
            entry("seed-defaults", "SEED_DEFAULTS"));

    private final AuditService auditService;

    @Override
    @SuppressWarnings("unchecked")
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        try {
            if (!(handler instanceof HandlerMethod)) return;

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal user)) return;   // anonymous calls

            String pattern = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            if (pattern == null) return;

            String prefix = prefixOf(pattern);
            if (prefix == null) return;
            String entityType = ENTITY_PREFIXES.get(prefix);

            String method = request.getMethod();
            if ("OPTIONS".equals(method) || "HEAD".equals(method)) return;

            int status = response.getStatus();
            boolean mutation = !"GET".equals(method);
            boolean sensitiveView = "GET".equals(method) && pattern.endsWith("/{id}")
                    && SENSITIVE_VIEW.contains(entityType);
            boolean denied = status == 403;
            if (!mutation && !sensitiveView && !denied) return;

            Map<String, String> vars = (Map<String, String>) request
                    .getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            Long entityId = parseLong(vars == null ? null : vars.get("id"));
            if (entityId == null) entityId = (Long) request.getAttribute(AuditResponseAdvice.ATTR_ENTITY_ID);
            Long patientId = (Long) request.getAttribute(AuditResponseAdvice.ATTR_PATIENT_ID);
            if (patientId == null && "PATIENT".equals(entityType)) patientId = entityId;

            String outcome = status < 400 ? "SUCCESS" : (status == 403 ? "DENIED" : "FAILED");
            String valueParam = request.getParameter("value");
            String details = valueParam == null ? null : "value=" + valueParam;

            auditService.record(new AuditService.Event(
                    user.institutionId(), user.userId(), user.username(), user.role().name(),
                    actionOf(method, pattern, prefix), entityType, entityId, patientId,
                    method, request.getRequestURI(), status, outcome,
                    AuditService.clientIp(request), details));
        } catch (Exception e) {
            // Auditing must never affect the response
        }
    }

    private String prefixOf(String pattern) {
        for (String prefix : ENTITY_PREFIXES.keySet()) {
            if (pattern.equals(prefix) || pattern.startsWith(prefix + "/")) return prefix;
        }
        return null;
    }

    private String actionOf(String method, String pattern, String prefix) {
        String tail = pattern.substring(prefix.length());           // "", "/{id}", "/{id}/dispense", ...
        if (tail.isEmpty() || tail.equals("/{id}")) {
            return switch (method) {
                case "POST" -> "CREATE";
                case "PUT", "PATCH" -> "UPDATE";
                case "DELETE" -> "DELETE";
                default -> tail.isEmpty() ? "LIST" : "VIEW";
            };
        }
        String segment = null;
        String[] parts = tail.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (!parts[i].isEmpty() && !parts[i].startsWith("{")) {
                segment = parts[i];
                break;
            }
        }
        if (segment == null) return method;
        if (segment.equals("items")) return "DELETE".equals(method) ? "REMOVE_ITEM" : "ADD_ITEM";
        return ACTION_NAMES.getOrDefault(segment, segment.toUpperCase().replace('-', '_'));
    }

    private Long parseLong(String s) {
        try {
            return s == null ? null : Long.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}