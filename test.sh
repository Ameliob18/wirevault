#!/usr/bin/env bash
# WireVault — Quick test script
# Usage: ./test.sh [BASE_URL]

BASE_URL="${1:-http://localhost:8080}"
VAULT_KEY="test-vault-$(date +%s)"
TARGET_URL="https://httpbin.org/post"

echo "=== WireVault Smoke Test ==="
echo "Base URL : $BASE_URL"
echo "Vault Key: $VAULT_KEY"
echo ""

echo "[1/4] Registering vault..."
curl -s -X POST "$BASE_URL/v1/ledger/vaults" \
  -H "Content-Type: application/json" \
  -d "{\"vaultKey\":\"$VAULT_KEY\",\"targetUrl\":\"$TARGET_URL\",\"signingSecret\":\"s3cr3t\"}" | jq .

echo ""
echo "[2/4] Ingesting a webhook..."
INGEST_RESP=$(curl -s -X POST "$BASE_URL/v1/ingest/$VAULT_KEY" \
  -H "Content-Type: application/json" \
  -d '{"event":"payment.created","amount":9900,"currency":"EUR","customer":"cus_123"}')
echo "$INGEST_RESP" | jq .
WEBHOOK_ID=$(echo "$INGEST_RESP" | jq -r '.id')

echo ""
echo "[3/4] Listing ledger..."
curl -s "$BASE_URL/v1/ledger/$VAULT_KEY?limit=5" | jq .

echo ""
echo "[4/4] Inspecting webhook $WEBHOOK_ID ..."
curl -s "$BASE_URL/v1/ledger/$VAULT_KEY/inspect/$WEBHOOK_ID" | jq .

echo ""
echo "=== Done. Check /metrics for Prometheus data. ==="
