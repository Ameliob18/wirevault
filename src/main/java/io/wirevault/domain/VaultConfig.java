package io.wirevault.domain;

public class VaultConfig {

    public String vaultKey;
    public String targetUrl;
    public String signingSecret;
    public boolean active;

    public static VaultConfig of(String vaultKey, String targetUrl, String signingSecret) {
        VaultConfig config = new VaultConfig();
        config.vaultKey = vaultKey;
        config.targetUrl = targetUrl;
        config.signingSecret = signingSecret;
        config.active = true;
        return config;
    }
}
