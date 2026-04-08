package io.wirevault.dispatcher;

import io.quarkus.scheduler.Scheduled;
import io.wirevault.domain.DeliveryAttempt;
import io.wirevault.domain.WebhookLedgerEntry;
import io.wirevault.domain.WebhookLedgerEntry.DeliveryStatus;
import io.wirevault.metrics.ThroughputMetrics;
import io.wirevault.repository.WebhookLedgerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;

@ApplicationScoped
public class WebhookDispatcher {

    private static final Logger LOG = Logger.getLogger(WebhookDispatcher.class);

    private static final long[] RETRY_DELAYS_SECONDS = {
            60L,
            300L,
            900L,
            3600L,
            21600L,
            43200L
    };

    private static final int MAX_ATTEMPTS = RETRY_DELAYS_SECONDS.length + 1;
    private static final int DISPATCH_BATCH_SIZE = 50;
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);

    @Inject
    WebhookLedgerRepository repository;

    @Inject
    ThroughputMetrics throughputMetrics;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .executor(Executors.newVirtualThreadPerTaskExecutor())
            .build();

    @Scheduled(every = "5s", identity = "dispatcher-poll")
    void dispatchPending() {
        repository.findPendingForDispatch(DISPATCH_BATCH_SIZE)
                .subscribe().with(
                        entries -> entries.forEach(this::dispatchOnVirtualThread),
                        err -> LOG.errorf("Dispatcher poll failed: %s", err.getMessage())
                );
    }

    private void dispatchOnVirtualThread(WebhookLedgerEntry entry) {
        Thread.ofVirtual()
                .name("dispatch-" + entry.id)
                .start(() -> deliver(entry));
    }

    private void deliver(WebhookLedgerEntry entry) {
        long start = System.currentTimeMillis();
        int nextAttemptNumber = entry.attempts + 1;

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(entry.targetUrl))
                    .timeout(HTTP_TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("X-WireVault-ID", entry.id.toString())
                    .header("X-WireVault-Attempt", String.valueOf(nextAttemptNumber))
                    .POST(HttpRequest.BodyPublishers.ofString(entry.payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long durationMs = System.currentTimeMillis() - start;

            DeliveryAttempt attempt = DeliveryAttempt.of(
                    entry.id, nextAttemptNumber, response.statusCode(),
                    truncate(response.body(), 2000), durationMs
            );
            repository.persistAttempt(attempt).await().indefinitely();

            if (isSuccess(response.statusCode())) {
                repository.updateAfterAttempt(entry.id, DeliveryStatus.DELIVERED, nextAttemptNumber, null, null)
                        .await().indefinitely();
                throughputMetrics.recordDelivery();
                LOG.infof("[%s] Delivered on attempt %d → HTTP %d in %dms", entry.id, nextAttemptNumber, response.statusCode(), durationMs);
            } else {
                handleFailure(entry, nextAttemptNumber, "HTTP " + response.statusCode() + ": " + truncate(response.body(), 200));
            }

        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - start;
            DeliveryAttempt attempt = DeliveryAttempt.of(entry.id, nextAttemptNumber, -1, e.getMessage(), durationMs);
            repository.persistAttempt(attempt).await().indefinitely();
            handleFailure(entry, nextAttemptNumber, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private void handleFailure(WebhookLedgerEntry entry, int attemptNumber, String error) {
        if (attemptNumber >= MAX_ATTEMPTS) {
            repository.updateAfterAttempt(entry.id, DeliveryStatus.FAILED, attemptNumber, error, null)
                    .await().indefinitely();
            LOG.warnf("[%s] Permanently failed after %d attempts. Last error: %s", entry.id, attemptNumber, error);
            throughputMetrics.recordFailure();
            return;
        }

        long delaySeconds = RETRY_DELAYS_SECONDS[attemptNumber - 1];
        Instant nextRetry = Instant.now().plusSeconds(delaySeconds);
        repository.updateAfterAttempt(entry.id, DeliveryStatus.DELIVERING, attemptNumber, error, nextRetry)
                .await().indefinitely();
        LOG.infof("[%s] Attempt %d failed. Retry in %ds at %s", entry.id, attemptNumber, delaySeconds, nextRetry);
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "…";
    }
}
