#!/bin/bash

SERVICE_PROVIDER="a.interchangedomain.com.nap.king_olav@slottet.no"
URL="https://a.interchangedomain.com:8797/"

docker_args=()
if [[ "${CLIENT_INTERACTIVE:-true}" == true ]]; then
  docker_args+=(-it)
fi
if [[ -n "${CLIENT_CID_FILE:-}" ]]; then
  docker_args+=(--cidfile "$CLIENT_CID_FILE")
fi

docker run \
  "${docker_args[@]}" \
  --rm \
  --network=systemtest-scripts_testing_net \
  --dns=172.26.1.1 \
  -v single-node-systemtest-keys-volume:/keys \
  -v "$PWD:/work" \
  --link systemtest-scripts-a-onboard-server-1:a.interchangedomain.com \
  --link systemtest-scripts-a-qpid-1:a.qpid.interchangedomain.com \
  onboard_rest_client -k /keys/${SERVICE_PROVIDER}.p12 -s password -t /keys/ca.interchangedomain.com.jks -w password $URL -u ${SERVICE_PROVIDER} "$@"
