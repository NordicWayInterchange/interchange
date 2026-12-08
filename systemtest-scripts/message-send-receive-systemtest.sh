#!/usr/bin/env bash
# End-to-end smoke test for the clustered systemtest environment (systemtest.sh).
#
# Steps:
#   1. Create a DENM capability on the sender node
#   2. Create a matching subscription on the receiver node
#   3. Create a matching delivery on the sender node and wait for routing
#   4. Start a listener, send one message, and verify that the exact message arrives
#   5. Clean up the capability, subscription, delivery, and listener on exit
#
# Usage:
#   ./message-send-receive-systemtest.sh [message-json]
#
# Environment variables (optional):
#   SENDER           Client script for capability + delivery (default: ./a_service_provider_client.sh)
#   RECEIVER         Client script for subscription          (default: SENDER; set ./b_service_provider_client.sh for cross-node)
#   TIMEOUT_SECONDS  Max seconds to wait per step            (default: 120)
set -euo pipefail

if [[ "${1:-}" == "--help" || "${1:-}" == "-h" ]]; then
  sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
fi

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

# --- Configuration & prerequisites -------------------------------------------

SCRIPT_DIR=$(cd "$(dirname "$0")" && pwd)
cd "$SCRIPT_DIR" # client wrapper scripts mount $PWD at /work inside the container

MESSAGE_FILE=${1:-smoke-test-json-template/message_king_olav_denm_no.json}
SENDER=${SENDER:-./a_service_provider_client.sh}
RECEIVER=${RECEIVER:-$SENDER}
TIMEOUT_SECONDS=${TIMEOUT_SECONDS:-120}

CAPABILITY_TEMPLATE="smoke-test-json-template/cap_king_olav_denm_no.json"
NETWORK_NAME="systemtest-scripts_testing_net"

command -v docker >/dev/null || fail "docker is required"
command -v jq >/dev/null || fail "jq is required"
[[ -r "$MESSAGE_FILE" ]] || fail "Cannot read message file: $MESSAGE_FILE"
[[ -r "$SENDER" && -r "$RECEIVER" ]] || fail "Cannot read client scripts: $SENDER / $RECEIVER"
docker network inspect "$NETWORK_NAME" >/dev/null 2>&1 || fail "Docker network '$NETWORK_NAME' not found.
       The clustered systemtest environment does not seem to be running.
       Start it first in another terminal, and leave it running:
         ./systemtest.sh
       Wait until all services have started, then re-run this script.
       (Note: ./single-node-systemtest.sh uses the same network name, so only
        one of systemtest.sh / single-node-systemtest.sh can run at a time.)"

# --- Working directory & cleanup ---------------------------------------------

RUN_DIR=$(mkdir -p .message-smoke-test && mktemp -d ".message-smoke-test/run.XXXXXX")
mkdir -p "$RUN_DIR/received"

RUN_ID=$(basename "$RUN_DIR")
PUBLICATION_ID="NO00000:SMOKE_${RUN_ID#run.}"
SELECTOR="messageType = 'DENM' AND originatingCountry = 'NO' AND publicationId = '$PUBLICATION_ID'"

CAPABILITY_ID=""
SUBSCRIPTION_ID=""
DELIVERY_ID=""
LISTENER_PID=""
LISTENER_CID_FILE="$RUN_DIR/receiver.cid"

run_client() {
  local client_script=$1
  shift
  CLIENT_INTERACTIVE=false bash "$client_script" "$@"
}

# `subscriptions add` / `subscriptions get` print a status line before the JSON object.
extract_json() {
  sed -n '/^{/,$p'
}

cleanup() {
  echo
  echo "Cleaning up listener and test resources..."
  if [[ -s "$LISTENER_CID_FILE" ]]; then
    docker stop --time 5 "$(<"$LISTENER_CID_FILE")" >/dev/null 2>&1 || true
  fi
  if [[ -n "$LISTENER_PID" ]]; then
    kill "$LISTENER_PID" 2>/dev/null || true
    wait "$LISTENER_PID" 2>/dev/null || true
  fi
  [[ -z "$DELIVERY_ID" ]]     || run_client "$SENDER"   deliveries    delete "$DELIVERY_ID"     >/dev/null 2>&1 || true
  [[ -z "$SUBSCRIPTION_ID" ]] || run_client "$RECEIVER" subscriptions delete "$SUBSCRIPTION_ID" >/dev/null 2>&1 || true
  [[ -z "$CAPABILITY_ID" ]]   || run_client "$SENDER"   capabilities  delete "$CAPABILITY_ID"   >/dev/null 2>&1 || true
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# --- Helpers -----------------------------------------------------------------

wait_for_resource_ready() {
  local client_script=$1
  local resource_type=$2 # "subscriptions" or "deliveries"
  local resource_id=$3
  local deadline=$((SECONDS + TIMEOUT_SECONDS))

  while (( SECONDS < deadline )); do
    local json status endpoint_count
    json=$(run_client "$client_script" "$resource_type" get "$resource_id" | extract_json)
    status=$(jq -r '.status' <<<"$json")
    endpoint_count=$(jq '.endpoints | length' <<<"$json")

    if [[ "$status" == "CREATED" && "$endpoint_count" -gt 0 ]]; then
      return 0
    fi
    if [[ "$status" != "REQUESTED" && "$status" != "CREATED" ]]; then
      fail "$resource_type $resource_id entered unexpected status: $status"
    fi
    sleep 2
  done

  fail "Timed out after ${TIMEOUT_SECONDS}s waiting for $resource_type $resource_id to become CREATED"
}

wait_until_capability_visible_to_receiver() {
  local deadline=$((SECONDS + TIMEOUT_SECONDS))
  while (( SECONDS < deadline )); do
    local match_count
    match_count=$(run_client "$RECEIVER" capabilities match "$SELECTOR" | extract_json | jq '.capabilities | length')
    if (( match_count > 0 )); then
      return 0
    fi
    sleep 2
  done
  fail "Timed out waiting for capability ($PUBLICATION_ID) to become visible on receiver"
}

wait_for_received_message() {
  local expected_file=$1
  local send_time=$SECONDS
  local resent=false
  local deadline=$((SECONDS + TIMEOUT_SECONDS))

  while (( SECONDS < deadline )); do
    for received_file in "$RUN_DIR"/received/file-*; do
      [[ -f "$received_file" && "$received_file" != *-metadata.txt ]] || continue
      if cmp -s "$expected_file" "$received_file"; then
        return 0
      fi
    done

    kill -0 "$LISTENER_PID" 2>/dev/null || fail "Receiver exited unexpectedly. Check $RUN_DIR/receive.log"

    # Cross-node routing (NeighbourDiscoverer + MessageCollector) is asynchronous and may finish
    # binding a few seconds after local endpoints report CREATED; re-send once if still waiting.
    if [[ "$SENDER" != "$RECEIVER" && "$resent" == false ]] && (( SECONDS - send_time >= 25 )); then
      echo "   Cross-node bridge may still be syncing; re-sending message once..."
      run_client "$SENDER" deliveries send -i "$DELIVERY_ID" -m "/work/$RUN_DIR/message.json" \
        >> "$RUN_DIR/send.log" 2>&1 || true
      resent=true
    fi

    sleep 1
  done

  fail "Did not receive expected message within ${TIMEOUT_SECONDS}s. Check logs in $RUN_DIR"
}

# --- Prepare test files ------------------------------------------------------

jq --arg id "$PUBLICATION_ID" \
  '.capabilities[0].application.publicationId = $id' \
  "$CAPABILITY_TEMPLATE" > "$RUN_DIR/capability.json"

jq --arg run_id "$RUN_ID" --arg id "$PUBLICATION_ID" \
  '.messages[0].messageText += ("\nsmoke-test:" + $run_id) | .messages[0].publicationId = $id' \
  "$MESSAGE_FILE" > "$RUN_DIR/message.json"

jq -j '.messages[0].messageText' "$RUN_DIR/message.json" > "$RUN_DIR/expected_body.txt"

# --- Run test steps ----------------------------------------------------------

echo "=== Interchange Send/Receive Smoke Test ==="
echo "Sender:   $SENDER"
echo "Receiver: $RECEIVER"
echo "Logs:     $RUN_DIR"
echo

echo "Step 1/4: Creating capability ($PUBLICATION_ID)..."
CAPABILITY_ID=$(run_client "$SENDER" capabilities add -f "/work/$RUN_DIR/capability.json" | jq -er '.capabilities[0].id')
echo "          Capability ID: $CAPABILITY_ID"

echo "Step 2/4: Creating subscription and waiting for queue..."
SUBSCRIPTION_ID=$(run_client "$RECEIVER" subscriptions add -s "$SELECTOR" | extract_json | jq -er '.subscriptions[0].id')
wait_for_resource_ready "$RECEIVER" subscriptions "$SUBSCRIPTION_ID"
echo "          Subscription ID: $SUBSCRIPTION_ID (CREATED)"

echo "Step 3/4: Creating delivery and waiting for routing..."
DELIVERY_ID=$(run_client "$SENDER" deliveries add -s "$SELECTOR" | jq -er '.deliveries[0].id')
wait_for_resource_ready "$SENDER" deliveries "$DELIVERY_ID"
wait_until_capability_visible_to_receiver
echo "          Delivery ID: $DELIVERY_ID (CREATED)"

echo "Step 4/4: Starting listener and sending test message..."
CLIENT_INTERACTIVE=false CLIENT_CID_FILE="$LISTENER_CID_FILE" \
  bash "$RECEIVER" subscriptions listen -i "$SUBSCRIPTION_ID" -d "/work/$RUN_DIR/received" \
  > "$RUN_DIR/receive.log" 2>&1 &
LISTENER_PID=$!

# Wait briefly until the JMS listener is connected to the broker queue before sending
for _ in {1..15}; do
  grep -q "Listening for messages" "$RUN_DIR/receive.log" 2>/dev/null && break
  kill -0 "$LISTENER_PID" 2>/dev/null || fail "Receiver failed to start. Check $RUN_DIR/receive.log"
  sleep 1
done

run_client "$SENDER" deliveries send -i "$DELIVERY_ID" -m "/work/$RUN_DIR/message.json" \
  > "$RUN_DIR/send.log" 2>&1 || fail "Sending message failed. Check $RUN_DIR/send.log"

wait_for_received_message "$RUN_DIR/expected_body.txt"

echo
echo "SUCCESS: Message was sent and received!"
echo "Logs and received message: $RUN_DIR"
