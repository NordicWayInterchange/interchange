#!/usr/bin/env bash
set -euo pipefail
umask 077

if [[ "${1:-}" == --help ]]; then
  echo "Usage: $0 [scenario-name]"
  echo "Choose the directory where you normally run the client wrapper."
  echo "The wizard asks for the client scripts, selector, capability, and message file."
  exit 0
fi
[[ $# -le 1 && "${1:-default}" =~ ^[a-zA-Z0-9_-]+$ ]] ||
  { echo "Use a scenario name containing only letters, numbers, underscores, or hyphens." >&2; exit 1; }

fail() {
  echo "Error: $*" >&2
  exit 1
}

ask() {
  local answer
  read -r -p "$1 [$2]: " answer || fail "Input ended"
  REPLY=${answer:-$2}
  [[ -n "$REPLY" ]] || fail "A value is required"
}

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
timeout_seconds=${TIMEOUT_SECONDS:-120}
[[ "$timeout_seconds" =~ ^[1-9][0-9]*$ ]] || fail "TIMEOUT_SECONDS must be a positive integer"

echo
echo "=== Service provider: send / receive ==="
if [[ ! -f ./a_service_provider_client.sh ]]; then
  script_dir=$(cd "$(dirname "$0")" && pwd)
  ask "Directory where you run the client wrapper" "$script_dir/../demo/single-node"
  cd "$REPLY" || fail "Cannot open $REPLY"
fi
state="$PWD/.message-smoke-test/${1:-default}"
mkdir -p "$state"
mkdir "$state/.lock" 2>/dev/null || fail "This scenario is already running (or has a stale .lock)"
listener_pid=
stop_container() {
  local id
  if [[ -s "$1" ]]; then
    id=$(<"$1")
    if docker container inspect "$id" >/dev/null 2>&1; then
      docker stop --time 5 "$id" >/dev/null
    fi
  fi
}
cleanup() {
  stop_container "$state/receiver.cid"
  stop_container "$state/client.cid"
  if [[ -n "$listener_pid" ]]; then
    kill "$listener_pid" 2>/dev/null || true
    wait "$listener_pid" 2>/dev/null || true
  fi
  rmdir "$state/.lock"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

client() {
  local wrapper=$1
  shift
  rm -f "$state/client.cid"
  CLIENT_INTERACTIVE=false CLIENT_CID_FILE="$state/client.cid" \
    "$timeout_command" --kill-after=5s "${timeout_seconds}s" bash "$wrapper" "$@"
}

create_once() {
  local response=$1 wrapper=$2
  shift 2
  if [[ -f "$response" ]]; then
    echo "  Using saved setup."
  else
    client "$wrapper" "$@" > "$response.pending"
    jq -e . "$response.pending" >/dev/null
    mv "$response.pending" "$response"
    echo "  Done."
  fi
}

wait_until_ready() {
  local wrapper=$1 resource=$2 id=$3 status deadline
  deadline=$((SECONDS + timeout_seconds))
  while (( SECONDS < deadline )); do
    client "$wrapper" "$resource" get "$id" > "$state/status.txt"
    # subscriptions get prints a line before the JSON.
    status=$(sed -n '/^{/,$p' "$state/status.txt" | jq -er '.status')
    case "$status" in
      CREATED)
        if sed -n '/^{/,$p' "$state/status.txt" | jq -e '.endpoints | length > 0' >/dev/null; then
          return
        fi
        ;;
      REQUESTED) ;;
      *) fail "$resource has status $status. See $state/status.txt" ;;
    esac
    sleep 2
  done
  fail "Timed out waiting for $resource. See $state/status.txt"
}

echo
echo "Scenario: ${1:-default} (setup is saved for next time)"
echo
if [[ -f "$state/sender" && -f "$state/receiver" ]]; then
  sender=$(<"$state/sender")
  receiver=$(<"$state/receiver")
  echo "Clients: $sender -> $receiver"
else
  ask "Sender client script" "./a_service_provider_client.sh"
  sender=$REPLY
  ask "Receiver client script (Enter for the same actor)" "$sender"
  receiver=$REPLY
  [[ -r "$sender" && -r "$receiver" ]] || fail "Cannot read the client scripts"
  printf '%s\n' "$sender" > "$state/sender"
  printf '%s\n' "$receiver" > "$state/receiver"
fi

echo
echo "1. Make capability"
if [[ ! -f "$state/capabilities.json" ]]; then
  ask "Capability JSON file (relative to this directory)" "cap_king_olav_denm_no.json"
  [[ -r "$REPLY" && "$REPLY" != /* && "$REPLY" != *..* ]] ||
    fail "Use a file inside this directory; Docker mounts it at /work"
  capability="/work/$REPLY"
else
  capability=
fi
create_once "$state/capabilities.json" "$sender" capabilities add -f "$capability"

echo
echo "2. Make subscription"
if [[ ! -f "$state/selector" ]]; then
  ask "Message selector" "messageType = 'DENM' AND originatingCountry = 'NO'"
  printf '%s\n' "$REPLY" > "$state/selector"
fi
selector=$(<"$state/selector")
create_once "$state/subscriptions.json" "$receiver" subscriptions add -s "$selector"

echo
echo "3. Make delivery"
create_once "$state/deliveries.json" "$sender" deliveries add -s "$selector"
subscription_id=$(jq -er '.subscriptions | select(length == 1) | .[0].id' "$state/subscriptions.json")
delivery_id=$(jq -er '.deliveries | select(length == 1) | .[0].id' "$state/deliveries.json")
echo "  Waiting for routing..."
wait_until_ready "$receiver" subscriptions "$subscription_id"
wait_until_ready "$sender" deliveries "$delivery_id"
echo "  Ready."

echo
echo "4. Send / receive"
ask "Message JSON file" "message_king_olav.json"
message_file=$REPLY
jq -e '.messages | length == 1 and (.[0].messageText | type == "string")' "$message_file" >/dev/null ||
  fail "Use a JSON file with one message containing messageText"
run_dir=$(mktemp -d "$state/run.XXXXXX")
container_dir="/work/${run_dir#"$PWD/"}"
mkdir "$run_dir/received"
# Distinguish this message from anything already queued.
jq --arg token "$(basename "$run_dir")" \
  '.messages[0].messageText += ("\nsmoke-test:" + $token)' "$message_file" > "$run_dir/message.json"
jq -j '.messages[0].messageText' "$run_dir/message.json" > "$run_dir/expected"

echo "  Starting receiver in the background..."
rm -f "$state/receiver.cid"
CLIENT_INTERACTIVE=false CLIENT_CID_FILE="$state/receiver.cid" \
  "$timeout_command" --kill-after=5s "${timeout_seconds}s" bash "$receiver" \
  subscriptions listen -i "$subscription_id" -d "$container_dir/received" \
  > "$run_dir/receive.log" 2>&1 &
listener_pid=$!
sleep 1
kill -0 "$listener_pid" 2>/dev/null || fail "Receiver could not start. See $run_dir/receive.log"
echo "  Sending your message..."
client "$sender" deliveries send -i "$delivery_id" -m "$container_dir/message.json" \
  > "$run_dir/send.log" 2>&1 || fail "Send failed. See $run_dir/send.log"

deadline=$((SECONDS + timeout_seconds))
while (( SECONDS < deadline )); do
  for received in "$run_dir"/received/file-*; do
    [[ -f "$received" && "$received" != *-metadata.txt ]] || continue
    if grep -Fq "Message written to $container_dir/received/$(basename "$received")," "$run_dir/receive.log" &&
      cmp -s "$run_dir/expected" "$received"; then
      echo
      echo "SUCCESS: your message was sent and received."
      echo "Logs and received message: $run_dir"
      echo "Run the same command again to send another message without rebuilding the setup."
      exit 0
    fi
  done
  kill -0 "$listener_pid" 2>/dev/null || fail "Receiver stopped. See $run_dir/receive.log"
  sleep 1
done
fail "No matching message received within ${timeout_seconds}s. See $run_dir"
