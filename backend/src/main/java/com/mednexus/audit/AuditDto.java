package com.mednexus.audit;

import java.time.LocalDateTime;

public final class AuditDto {

    private AuditDto() {}

    public record Response(Long id, LocalDateTime createdAt, String username, String role, Long institutionId,
                           String action, String entityType, Long entityId, String details, String ipAddress) {

        public static Response from(AuditLog a) {
            return new Response(a.getId(), a.getCreatedAt(), a.getUsername(), a.getRole(), a.getInstitutionId(),
                    a.getAction(), a.getEntityType(), a.getEntityId(), a.getDetails(), a.getIpAddress());
        }
    }

    public record Summary(long eventsLast24h, long failedLoginsLast24h, long accessEventsLast24h) {}
}
