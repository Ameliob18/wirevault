package io.wirevault.ingestor;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.mutiny.Uni;
import io.wirevault.cache.VaultKeyCache;
import io.wirevault.domain.WebhookLedgerEntry;
import io.wirevault.metrics.ThroughputMetrics;
import io.wirevault.repository.WebhookLedgerRepository;
import io.wirevault.websocket.DashboardBroadcaster;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.HashMap;
import java.util.Map;

@Path("/v1/ingest")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class WebhookIngestorResource {

    @Inject
    VaultKeyCache vaultKeyCache;

    @Inject
    WebhookLedgerRepository repository;

    @Inject
    DashboardBroadcaster broadcaster;

    @Inject
    ThroughputMetrics throughputMetrics;

    @Inject
    ObjectMapper objectMapper;

    @POST
    @Path("/{vault_key}")
    public Uni<Response> ingest(
            @PathParam("vault_key") String vaultKey,
            @Context HttpHeaders httpHeaders,
            String rawBody) {

        return vaultKeyCache.isValid(vaultKey)
                .chain(valid -> {
                    if (!valid) {
                        return Uni.createFrom().item(
                                Response.status(Response.Status.UNAUTHORIZED)
                                        .entity(Map.of("error", "Unknown vault key"))
                                        .build()
                        );
                    }
                    return vaultKeyCache.getTargetUrl(vaultKey)
                            .chain(targetUrl -> persistAndDispatch(vaultKey, rawBody, httpHeaders, targetUrl));
                });
    }

    private Uni<Response> persistAndDispatch(String vaultKey, String rawBody, HttpHeaders httpHeaders, String targetUrl) {
        String headersJson = buildHeadersJson(httpHeaders);
        WebhookLedgerEntry entry = WebhookLedgerEntry.create(vaultKey, rawBody, headersJson, targetUrl);

        return repository.persist(entry)
                .invoke(() -> {
                    throughputMetrics.recordIngestion();
                    broadcaster.broadcast(entry);
                })
                .replaceWith(Response.accepted(
                        Map.of(
                                "id", entry.id.toString(),
                                "status", "ACCEPTED",
                                "vault_key", vaultKey
                        )
                ).build());
    }

    private String buildHeadersJson(HttpHeaders httpHeaders) {
        Map<String, String> headersMap = new HashMap<>();
        httpHeaders.getRequestHeaders().forEach((name, values) -> {
            if (!name.equalsIgnoreCase("Authorization")) {
                headersMap.put(name, String.join(", ", values));
            }
        });
        try {
            return objectMapper.writeValueAsString(headersMap);
        } catch (Exception e) {
            return "{}";
        }
    }
}
