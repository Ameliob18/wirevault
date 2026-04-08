CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS webhook_ledger (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    vault_key       VARCHAR(64) NOT NULL,
    payload         JSONB       NOT NULL,
    headers         JSONB       NOT NULL,
    target_url      TEXT        NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts        INT         NOT NULL DEFAULT 0,
    last_error      TEXT,
    next_retry_at   TIMESTAMP,
    created_at      TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS delivery_attempts (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    webhook_id      UUID        NOT NULL REFERENCES webhook_ledger(id) ON DELETE CASCADE,
    attempt_number  INT         NOT NULL,
    http_status     INT         NOT NULL,
    response_body   TEXT,
    duration_ms     BIGINT      NOT NULL,
    attempted_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ledger_vault_status
    ON webhook_ledger(vault_key, status);

CREATE INDEX IF NOT EXISTS idx_ledger_next_retry
    ON webhook_ledger(next_retry_at)
    WHERE status IN ('PENDING', 'DELIVERING');

CREATE INDEX IF NOT EXISTS idx_ledger_payload_gin
    ON webhook_ledger USING GIN (payload);

CREATE INDEX IF NOT EXISTS idx_ledger_created_at
    ON webhook_ledger(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_attempts_webhook_id
    ON delivery_attempts(webhook_id);
