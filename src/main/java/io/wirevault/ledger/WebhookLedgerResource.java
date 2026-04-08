package io.wirevault.ledger;

import io.smallrye.mutiny.Uni;
import io.wirevault.cache.VaultKeyCache;
import io.wirevault.domain.VaultConfig;
import io.wirevault.domain.WebhookLedgerEntry;
import io.wirevault.repository.WebhookLedgerRepository;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;
import java.util.UUID;

@Path("/v1/ledger")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class WebhookLedgerResource {

    @Inject
    WebhookLedgerRepository repository;

    @Inject
    VaultKeyCache vaultKeyCache;

    @POST
    @Path("/vaults")
    public Uni<Response> registerVault(VaultConfig config) {
        return vaultKeyCache.register(config)
                .replaceWith(Response.status(Response.Status.CREATED)
                        .entity(Map.of(
                                "vault_key", config.vaultKey,
                                "target_url", config.targetUrl,
                                "status", "REGISTERED"
                        ))
                        .build());
    }

    @GET
    @Path("/{vault_key}")
    public Uni<Response> list(
            @PathParam("vault_key") String vaultKey,
            @QueryParam("limit") @DefaultValue("50") int limit) {

        return repository.listByVault(vaultKey, Math.min(limit, 500))
                .map(entries -> Response.ok(entries).build());
    }

    @GET
    @Path("/all")
    public Uni<Response> listAll(@QueryParam("limit") @DefaultValue("50") int limit) {
        return repository.listAll(Math.min(limit, 500))
                .map(entries -> Response.ok(entries).build());
    }

    @GET
    @Path("/{vault_key}/inspect/{id}")
    public Uni<Response> inspect(
            @PathParam("vault_key") String vaultKey,
            @PathParam("id") UUID id) {

        return repository.findById(id)
                .chain(entry -> {
                    if (entry == null) {
                        return Uni.createFrom().item(
                                Response.status(Response.Status.NOT_FOUND)
                                        .entity(Map.of("error", "Webhook not found"))
                                        .build()
                        );
                    }
                    return repository.findAttemptsByWebhookId(id)
                            .map(attempts -> Response.ok(new InspectResponse(entry, attempts)).build());
                });
    }

    @POST
    @Path("/{vault_key}/replay/{id}")
    public Uni<Response> replay(
            @PathParam("vault_key") String vaultKey,
            @PathParam("id") UUID id) {

        return repository.findById(id)
                .chain(entry -> {
                    if (entry == null) {
                        return Uni.createFrom().item(
                                Response.status(Response.Status.NOT_FOUND)
                                        .entity(Map.of("error", "Webhook not found"))
                                        .build()
                        );
                    }
                    return repository.resetForReplay(id)
                            .replaceWith(Response.accepted(
                                    Map.of(
                                            "id", id.toString(),
                                            "status", "QUEUED_FOR_REPLAY",
                                            "message", "Webhook will be retried immediately"
                                    )
                            ).build());
                });
    }

    @GET
    @Path("/{vault_key}/search")
    public Uni<Response> search(
            @PathParam("vault_key") String vaultKey,
            @QueryParam("q") String jsonQuery,
            @QueryParam("limit") @DefaultValue("20") int limit) {

        if (jsonQuery == null || jsonQuery.isBlank()) {
            return Uni.createFrom().item(
                    Response.status(Response.Status.BAD_REQUEST)
                            .entity(Map.of("error", "Query parameter 'q' is required (JSONB path expression)"))
                            .build()
            );
        }

        return repository.search(vaultKey, jsonQuery, Math.min(limit, 200))
                .map(entries -> Response.ok(entries).build());
    }

    public record InspectResponse(WebhookLedgerEntry webhook, java.util.List<io.wirevault.domain.DeliveryAttempt> attempts) {}
}
