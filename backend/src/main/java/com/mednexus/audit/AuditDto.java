package com.mednexus.audit;

import java.time.LocalDateTime;

public final class AuditDto {

    private AuditDto() {}

    public record Entry(Long id, LocalDateTime createdAt, Long institutionId, String institutionName,
                        Long userId, String username, String userFullName, String role,
                        String action, String entityType, Long entityId,
                        Long patientId, String patientName, String patientMrn,
                        String httpMethod, String path, Integer statusCode, String outcome,
                        String ipAddress, String details) {}

    public record Summary(long events24h, long failedLogins24h, long denied24h, long patientViews24h) {}
}