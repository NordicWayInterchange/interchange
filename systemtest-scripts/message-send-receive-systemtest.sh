#!/usr/bin/env bash
# Sends one message and checks that it is received.
# Creates a capability, subscription and delivery, then deletes them again on exit.
#
# Usage: ./message-send-receive-systemtest.sh [message-json]
#   message-json  JSON file with one message containing "messageText"
#                 (default: messages/message_king_olav_denm_no.json)
# Environment:
#   SENDER           client wrapper that creates the capability and delivery
#                    (default: ./a_service_provider_client.sh)
#   RECEIVER         client wrapper that creates the subscription (default: SENDER)
#   TIMEOUT_SECONDS  maximum wait per step (default: 120)
#   CAPABILITY_WAIT_SECONDS  wait after adding the capability (default: 20)
set -euo pipefail
umask 077

if [[ "${1:-}" == --help ]]; then
  sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
fi

fail() {
  echo "Error: $*" >&2
  exit 1
}

script_dir=$(cd "$(dirname "$0")" && pwd)
message_file=${1:-$script_dir/messages/message_king_olav_denm_no.json}
sender=${SENDER:-./a_service_provider_client.sh}
receiver=${RECEIVER:-$sender}
timeout_seconds=${TIMEOUT_SECONDS:-120}
capability_wait_seconds=${CAPABILITY_WAIT_SECONDS:-20}

for tool in docker jq; do
  command -v "$tool" >/dev/null || fail "$tool is required"
done
if command -v timeout >/dev/null; then
  timeout_command=timeout
elif command -v gtimeout >/dev/null; then
  timeout_command=gtimeout
else
  fail "Install GNU timeout first (macOS: brew install coreutils)"
fi
[[ "$timeout_seconds" =~ ^[1-9][0-9]*$ ]] || fail "TIMEOUT_SECONDS must be a positive integer"
[[ -r "$message_file" ]] || fail "Cannot read message file $message_file"
jq -e '(.messages | length) == 1 and (.messages[0].messageText | type == "string")' "$message_file" >/dev/null ||
  fail "Use a JSON file with one message containing messageText"

# The client wrappers mount this directory at /work, so run from here.
cd "$script_dir"
[[ -r "$sender" && -r "$receiver" ]] || fail "Cannot read the client scripts"

capability_file=json/cap_king_olav_denm_no.json
selector="messageType = 'DENM' AND originatingCountry = 'NO'"

run_dir=$(mkdir -p .message-smoke-test && mktemp -d ".message-smoke-test/run.XXXXXX")
mkdir "$run_dir/received"
listener_pid=
listener_cid="$run_dir/receiver.cid"
capability_id=
subscription_id=
delivery_id=

# Stop the listener and delete what this run created, even after Ctrl+C.
cleanup() {
  if [[ -s "$listener_cid" ]]; then
    docker stop --time 5 "$(<"$listener_cid")" >/dev/null 2>&1 || true
  fi
  if [[ -n "$listener_pid" ]]; then
    kill "$listener_pid" 2>/dev/null || true
    wait "$listener_pid" 2>/dev/null || true
  fi
  [[ -z "$delivery_id" ]] || run_client "$sender" deliveries delete "$delivery_id" >/dev/null 2>&1 || true
  [[ -z "$subscription_id" ]] || run_client "$receiver" subscriptions delete "$subscription_id" >/dev/null 2>&1 || true
  [[ -z "$capability_id" ]] || run_client "$sender" capabilities delete "$capability_id" >/dev/null 2>&1 || true
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

run_client() {
  local wrapper=$1
  shift
  CLIENT_INTERACTIVE=false "$timeout_command" --kill-after=5s "${timeout_seconds}s" bash "$wrapper" "$@"
}

wait_until_ready() {
  local wrapper=$1 resource=$2 id=$3 status deadline output
  deadline=$((SECONDS + timeout_seconds))
  while (( SECONDS < deadline )); do
    output=$(run_client "$wrapper" "$resource" get "$id")
    # subscriptions get prints a line before the JSON.
    status=$(sed -n '/^{/,$p' <<<"$output" | jq -er '.status')
    case "$status" in
      CREATED)
        if sed -n '/^{/,$p' <<<"$output" | jq -e '.endpoints | length > 0' >/dev/null; then
          return
        fi
        ;;
      REQUESTED) ;;
      *) fail "$resource $id has status $status" ;;
    esac
    sleep 2
  done
  fail "Timed out waiting for $resource $id"
}

# Copy the message and add a marker, so this run's message is easy to recognise.
token=$(basename "$run_dir")
# The message must use the publicationId of the capability, or it is not routed.
publication_id=$(jq -r '.capabilities[0].application.publicationId' "$capability_file")
jq --arg token "$token" --arg id "$publication_id" \
  '.messages[0].messageText += ("\nsmoke-test:" + $token) | .messages[0].publicationId = $id' \
  "$message_file" > "$run_dir/message.json"
jq -j '.messages[0].messageText' "$run_dir/message.json" > "$run_dir/expected"

echo "Sender:   $sender"
echo "Receiver: $receiver"
echo "Logs:     $run_dir"
echo

echo "1. Creating capability"
capability_id=$(run_client "$sender" capabilities add -f "/work/$capability_file" | jq -er '.capabilities[0].id')

# The CLI does not show capability status. Activation takes a few seconds.
echo "   Waiting ${capability_wait_seconds} seconds for the capability to be activated"
sleep "$capability_wait_seconds"

echo "2. Creating subscription"
subscription_id=$(run_client "$receiver" subscriptions add -s "$selector" | sed -n '/^{/,$p' | jq -er '.subscriptions[0].id')

echo "3. Creating delivery and waiting for routing"
delivery_id=$(run_client "$sender" deliveries add -s "$selector" | jq -er '.deliveries[0].id')
wait_until_ready "$receiver" subscriptions "$subscription_id"
wait_until_ready "$sender" deliveries "$delivery_id"

echo "4. Sending and receiving"
# Start the receiver first, so it is ready before the message is sent.
CLIENT_INTERACTIVE=false CLIENT_CID_FILE="$listener_cid" \
  "$timeout_command" --kill-after=5s "${timeout_seconds}s" bash "$receiver" \
  subscriptions listen -i "$subscription_id" -d "/work/$run_dir/received" \
  > "$run_dir/receive.log" 2>&1 &
listener_pid=$!
sleep 1
kill -0 "$listener_pid" 2>/dev/null || fail "Receiver could not start. See $run_dir/receive.log"

run_client "$sender" deliveries send -i "$delivery_id" -m "/work/$run_dir/message.json" \
  > "$run_dir/send.log" 2>&1 || fail "Send failed. See $run_dir/send.log"

deadline=$((SECONDS + timeout_seconds))
while (( SECONDS < deadline )); do
  for received in "$run_dir"/received/file-*; do
    [[ -f "$received" && "$received" != *-metadata.txt ]] || continue
    if cmp -s "$run_dir/expected" "$received"; then
      echo
      echo "SUCCESS: the message was sent and received."
      echo "Logs and received message: $run_dir"
      exit 0
    fi
  done
  kill -0 "$listener_pid" 2>/dev/null || fail "Receiver stopped. See $run_dir/receive.log"
  sleep 1
done
fail "No matching message received within ${timeout_seconds}s. See $run_dir"
