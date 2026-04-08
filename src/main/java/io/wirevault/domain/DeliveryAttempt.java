package io.wirevault.domain;

import java.time.Instant;
import java.util.UUID;

public class DeliveryAttempt {

    public UUID id;
    public UUID webhookId;
    public int attemptNumber;
    public int httpStatus;
    public String responseBody;
    public long durationMs;
    public Instant attemptedAt;

    public static DeliveryAttempt of(UUID webhookId, int attemptNumber, int httpStatus, String responseBody, long durationMs) {
        DeliveryAttempt attempt = new DeliveryAttempt();
        attempt.id = UUID.randomUUID();
        attempt.webhookId = webhookId;
        attempt.attemptNumber = attemptNumber;
        attempt.httpStatus = httpStatus;
        attempt.responseBody = responseBody;
        attempt.durationMs = durationMs;
        attempt.attemptedAt = Instant.now();
        return attempt;
    }
}
