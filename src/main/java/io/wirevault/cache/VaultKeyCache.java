package io.wirevault.cache;

import io.quarkus.redis.datasource.ReactiveRedisDataSource;
import io.quarkus.redis.datasource.value.ReactiveValueCommands;
import io.smallrye.mutiny.Uni;
import io.wirevault.domain.VaultConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Duration;

@ApplicationScoped
public class VaultKeyCache {

    private static final String KEY_PREFIX = "wirevault:vaultkey:";
    private static final Duration TTL = Duration.ofMinutes(10);

    private final ReactiveValueCommands<String, String> valueCommands;

    @Inject
    public VaultKeyCache(ReactiveRedisDataSource redisDataSource) {
        this.valueCommands = redisDataSource.value(String.class, String.class);
    }

    public Uni<Boolean> isValid(String vaultKey) {
        return valueCommands.get(KEY_PREFIX + vaultKey)
                .onItem().transform(val -> val != null);
    }

    public Uni<String> getTargetUrl(String vaultKey) {
        return valueCommands.get(KEY_PREFIX + vaultKey + ":url");
    }

    public Uni<Void> register(VaultConfig config) {
        return valueCommands.setex(KEY_PREFIX + config.vaultKey, TTL.toSeconds(), "1")
                .chain(() -> valueCommands.setex(KEY_PREFIX + config.vaultKey + ":url", TTL.toSeconds(), config.targetUrl))
                .replaceWithVoid();
    }

    public Uni<Void> invalidate(String vaultKey) {
        return valueCommands.getdel(KEY_PREFIX + vaultKey)
                .chain(() -> valueCommands.getdel(KEY_PREFIX + vaultKey + ":url"))
                .replaceWithVoid();
    }
}
