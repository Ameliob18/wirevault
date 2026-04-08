package io.wirevault.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class ThroughputMetrics {

    private final Counter ingestionsCounter;
    private final Counter deliveriesCounter;
    private final Counter failuresCounter;

    @Inject
    public ThroughputMetrics(MeterRegistry registry) {
        this.ingestionsCounter = Counter.builder("wirevault.webhooks.ingested")
                .description("Total webhooks received")
                .register(registry);

        this.deliveriesCounter = Counter.builder("wirevault.webhooks.delivered")
                .description("Total webhooks successfully delivered")
                .register(registry);

        this.failuresCounter = Counter.builder("wirevault.webhooks.failed")
                .description("Total webhooks permanently failed")
                .register(registry);
    }

    public void recordIngestion() {
        ingestionsCounter.increment();
    }

    public void recordDelivery() {
        deliveriesCounter.increment();
    }

    public void recordFailure() {
        failuresCounter.increment();
    }
}
