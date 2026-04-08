package io.wirevault.domain;

import java.time.Instant;
import java.util.UUID;

public class WebhookLedgerEntry {

    public UUID id;
    public String vaultKey;
    public String payload;
    public String headers;
    public String targetUrl;
    public DeliveryStatus status;
    public int attempts;
    public String lastError;
    public Instant nextRetryAt;
    public Instant createdAt;

    public enum DeliveryStatus {
        PENDING, DELIVERING, DELIVERED, FAILED
    }

    public static WebhookLedgerEntry create(String vaultKey, String payload, String headers, String targetUrl) {
        WebhookLedgerEntry entry = new WebhookLedgerEntry();
        entry.id = UUID.randomUUID();
        entry.vaultKey = vaultKey;
        entry.payload = payload;
        entry.headers = headers;
        entry.targetUrl = targetUrl;
        entry.status = DeliveryStatus.PENDING;
        entry.attempts = 0;
        entry.createdAt = Instant.now();
        return entry;
    }
}
