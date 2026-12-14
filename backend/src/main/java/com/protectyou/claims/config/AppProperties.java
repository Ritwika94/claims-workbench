package com.protectyou.claims.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String corsAllowedOrigins,
        String storageDir,
        boolean seedDemoData,
        Outbox outbox,
        RepairerGateway repairerGateway,
        int staleAfterDays,
        int firstContactSlaHours) {

    public record Outbox(boolean enabled, long pollIntervalMs, int maxAttempts, long baseBackoffSeconds) {}

    public record RepairerGateway(double failureRate, long latencyMs) {}
}
