package com.mednexus.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Stops an online deployment from running with the secrets published in this repository. */
@Component
public class SecretsGuard {

    @Value("${app.security.require-secure-secrets}")
    private boolean required;
    @Value("${app.jwt.secret}")
    private String jwtSecret;
    @Value("${app.seed.super-admin-password}")
    private String adminPassword;

    @PostConstruct
    void check() {
        if (!required) return;
        if (jwtSecret.startsWith("change-this") || jwtSecret.startsWith("local-dev") || jwtSecret.length() < 32) {
            throw new IllegalStateException("Set JWT_SECRET to your own random value of at least 32 characters");
        }
        if (adminPassword.equals("Admin@12345") || adminPassword.length() < 10) {
            throw new IllegalStateException("Set SUPER_ADMIN_PASSWORD to your own password of at least 10 characters");
        }
    }
}
