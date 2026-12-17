#!/usr/bin/env bash
# End-to-end check of a running API: ./scripts/smoke-test.sh [base-url]
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"
API="$BASE_URL/api/v1/franchises"
JSON='Content-Type: application/json'

fail() { echo "FAIL: $*" >&2; exit 1; }
field() { sed -E "s/.*\"$1\":\"?([^\",}]*).*/\1/"; }

echo "Health..."
curl -fsS "$BASE_URL/actuator/health" | grep -q '"UP"' || fail "health is not UP"

NAME="smoke-$(date +%s)"
echo "Create franchise $NAME..."
FID=$(curl -fsS -X POST "$API" -H "$JSON" -d "{\"name\":\"$NAME\"}" | field id)

echo "Add branches and products..."
B1=$(curl -fsS -X POST "$API/$FID/branches" -H "$JSON" -d '{"name":"North"}' | field id)
B2=$(curl -fsS -X POST "$API/$FID/branches" -H "$JSON" -d '{"name":"South"}' | field id)
P1=$(curl -fsS -X POST "$API/$FID/branches/$B1/products" -H "$JSON" -d '{"name":"Fries","stock":10}' | field id)
curl -fsS -X POST "$API/$FID/branches/$B1/products" -H "$JSON" -d '{"name":"Burger","stock":50}' >/dev/null
P3=$(curl -fsS -X POST "$API/$FID/branches/$B2/products" -H "$JSON" -d '{"name":"Soda","stock":5}' | field id)

echo "Update stock and delete product..."
curl -fsS -X PATCH "$API/$FID/branches/$B1/products/$P1/stock" -H "$JSON" -d '{"stock":100}' \
  | grep -q '"stock":100' || fail "stock not updated"
curl -fsS -X DELETE "$API/$FID/branches/$B2/products/$P3" -o /dev/null

echo "Top stock products..."
TOP=$(curl -fsS "$API/$FID/top-stock-products")
echo "$TOP"
echo "$TOP" | grep -q '"productName":"Fries"' || fail "Fries should be the top product of North"
[ "$(echo "$TOP" | grep -o '"branchId"' | wc -l)" -eq 1 ] || fail "only North has products"

echo "Rename franchise..."
curl -fsS -X PATCH "$API/$FID/name" -H "$JSON" -d "{\"name\":\"$NAME-renamed\"}" \
  | grep -q "$NAME-renamed" || fail "franchise not renamed"

echo "Smoke test OK"
