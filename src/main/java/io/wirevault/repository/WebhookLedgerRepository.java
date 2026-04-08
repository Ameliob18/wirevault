package io.wirevault.repository;

import io.smallrye.mutiny.Uni;
import io.vertx.mutiny.pgclient.PgPool;
import io.vertx.mutiny.sqlclient.Row;
import io.vertx.mutiny.sqlclient.Tuple;
import io.wirevault.domain.DeliveryAttempt;
import io.wirevault.domain.WebhookLedgerEntry;
import io.wirevault.domain.WebhookLedgerEntry.DeliveryStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class WebhookLedgerRepository {

    @Inject
    PgPool client;

    public Uni<Void> persist(WebhookLedgerEntry entry) {
        Tuple params = Tuple.tuple();
        params.addValue(entry.id);
        params.addValue(entry.vaultKey);
        params.addValue(entry.payload);
        params.addValue(entry.headers);
        params.addValue(entry.targetUrl);
        params.addValue(entry.status.name());
        params.addValue(entry.attempts);
        params.addValue(LocalDateTime.ofInstant(entry.createdAt, ZoneOffset.UTC));

        return client.preparedQuery("""
                INSERT INTO webhook_ledger (id, vault_key, payload, headers, target_url, status, attempts, created_at)
                VALUES ($1, $2, $3::jsonb, $4::jsonb, $5, $6, $7, $8)
                """)
                .execute(params)
                .replaceWithVoid();
    }

    public Uni<List<WebhookLedgerEntry>> listByVault(String vaultKey, int limit) {
        return client.preparedQuery("""
                SELECT * FROM webhook_ledger
                WHERE vault_key = $1
                ORDER BY created_at DESC
                LIMIT $2
                """)
                .execute(Tuple.of(vaultKey, limit))
                .onItem().transform(rows -> {
                    List<WebhookLedgerEntry> result = new java.util.ArrayList<>();
                    for (Row row : rows) {
                        result.add(mapRow(row));
                    }
                    return result;
                });
    }

    public Uni<List<WebhookLedgerEntry>> listAll(int limit) {
        return client.preparedQuery("""
                SELECT * FROM webhook_ledger
                ORDER BY created_at DESC
                LIMIT $1
                """)
                .execute(Tuple.of(limit))
                .onItem().transform(rows -> {
                    List<WebhookLedgerEntry> result = new java.util.ArrayList<>();
                    for (Row row : rows) {
                        result.add(mapRow(row));
                    }
                    return result;
                });
    }

    public Uni<WebhookLedgerEntry> findById(UUID id) {
        return client.preparedQuery("SELECT * FROM webhook_ledger WHERE id = $1")
                .execute(Tuple.of(id))
                .onItem().transform(rows -> {
                    if (rows.rowCount() == 0) return null;
                    return mapRow(rows.iterator().next());
                });
    }

    public Uni<List<WebhookLedgerEntry>> findPendingForDispatch(int limit) {
        return client.preparedQuery("""
                SELECT * FROM webhook_ledger
                WHERE status IN ('PENDING', 'DELIVERING')
                  AND (next_retry_at IS NULL OR next_retry_at <= NOW())
                ORDER BY created_at ASC
                LIMIT $1
                FOR UPDATE SKIP LOCKED
                """)
                .execute(Tuple.of(limit))
                .onItem().transform(rows -> {
                    List<WebhookLedgerEntry> result = new java.util.ArrayList<>();
                    for (Row row : rows) {
                        result.add(mapRow(row));
                    }
                    return result;
                });
    }

    public Uni<Void> updateAfterAttempt(UUID id, DeliveryStatus status, int attempts, String lastError, Instant nextRetryAt) {
        LocalDateTime nextRetry = nextRetryAt != null ? LocalDateTime.ofInstant(nextRetryAt, ZoneOffset.UTC) : null;
        return client.preparedQuery("""
                UPDATE webhook_ledger
                SET status = $2, attempts = $3, last_error = $4, next_retry_at = $5
                WHERE id = $1
                """)
                .execute(Tuple.of(id, status.name(), attempts, lastError, nextRetry))
                .replaceWithVoid();
    }

    public Uni<Void> resetForReplay(UUID id) {
        return client.preparedQuery("""
                UPDATE webhook_ledger
                SET status = 'PENDING', next_retry_at = NULL, last_error = NULL
                WHERE id = $1
                """)
                .execute(Tuple.of(id))
                .replaceWithVoid();
    }

    public Uni<Void> persistAttempt(DeliveryAttempt attempt) {
        Tuple params = Tuple.tuple();
        params.addValue(attempt.id);
        params.addValue(attempt.webhookId);
        params.addValue(attempt.attemptNumber);
        params.addValue(attempt.httpStatus);
        params.addValue(attempt.responseBody);
        params.addValue(attempt.durationMs);
        params.addValue(LocalDateTime.ofInstant(attempt.attemptedAt, ZoneOffset.UTC));

        return client.preparedQuery("""
                INSERT INTO delivery_attempts (id, webhook_id, attempt_number, http_status, response_body, duration_ms, attempted_at)
                VALUES ($1, $2, $3, $4, $5, $6, $7)
                """)
                .execute(params)
                .replaceWithVoid();
    }

    public Uni<List<DeliveryAttempt>> findAttemptsByWebhookId(UUID webhookId) {
        return client.preparedQuery("""
                SELECT * FROM delivery_attempts
                WHERE webhook_id = $1
                ORDER BY attempt_number ASC
                """)
                .execute(Tuple.of(webhookId))
                .onItem().transform(rows -> {
                    List<DeliveryAttempt> result = new java.util.ArrayList<>();
                    for (Row row : rows) {
                        result.add(mapAttemptRow(row));
                    }
                    return result;
                });
    }

    public Uni<List<WebhookLedgerEntry>> search(String vaultKey, String jsonPath, int limit) {
        return client.preparedQuery("""
                SELECT * FROM webhook_ledger
                WHERE vault_key = $1
                  AND payload @> $2::jsonb
                ORDER BY created_at DESC
                LIMIT $3
                """)
                .execute(Tuple.of(vaultKey, jsonPath, limit))
                .onItem().transform(rows -> {
                    List<WebhookLedgerEntry> result = new java.util.ArrayList<>();
                    for (Row row : rows) {
                        result.add(mapRow(row));
                    }
                    return result;
                });
    }

    private WebhookLedgerEntry mapRow(Row row) {
        WebhookLedgerEntry entry = new WebhookLedgerEntry();
        entry.id = row.getUUID("id");
        entry.vaultKey = row.getString("vault_key");
        entry.payload = row.getString("payload");
        entry.headers = row.getString("headers");
        entry.targetUrl = row.getString("target_url");
        entry.status = DeliveryStatus.valueOf(row.getString("status"));
        entry.attempts = row.getInteger("attempts");
        entry.lastError = row.getString("last_error");
        LocalDateTime nextRetry = row.getLocalDateTime("next_retry_at");
        entry.nextRetryAt = nextRetry != null ? nextRetry.toInstant(ZoneOffset.UTC) : null;
        LocalDateTime created = row.getLocalDateTime("created_at");
        entry.createdAt = created != null ? created.toInstant(ZoneOffset.UTC) : Instant.now();
        return entry;
    }

    private DeliveryAttempt mapAttemptRow(Row row) {
        DeliveryAttempt attempt = new DeliveryAttempt();
        attempt.id = row.getUUID("id");
        attempt.webhookId = row.getUUID("webhook_id");
        attempt.attemptNumber = row.getInteger("attempt_number");
        attempt.httpStatus = row.getInteger("http_status");
        attempt.responseBody = row.getString("response_body");
        attempt.durationMs = row.getLong("duration_ms");
        LocalDateTime attempted = row.getLocalDateTime("attempted_at");
        attempt.attemptedAt = attempted != null ? attempted.toInstant(ZoneOffset.UTC) : Instant.now();
        return attempt;
    }
}
