package com.mednexus.audit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_log")
@Getter
@Setter
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id")
    private Long institutionId;

    @Column(name = "user_id")
    private Long userId;

    @Column(length = 50)
    private String username;

    @Column(length = 30)
    private String role;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(name = "entity_type", length = 30)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(name = "patient_id")
    private Long patientId;

    @Column(name = "http_method", length = 10)
    private String httpMethod;

    @Column(length = 200)
    private String path;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(nullable = false, length = 10)
    private String outcome;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(length = 300)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}