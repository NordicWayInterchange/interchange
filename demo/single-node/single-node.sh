#!/bin/bash
set -euo pipefail

export IMAGE_TAG=$(<version)
export NAP_TAG=$(<nap_version)
# Published GHCR images are linux/amd64-only; let Docker emulate them on Apple Silicon.
export DOCKER_DEFAULT_PLATFORM=${DOCKER_DEFAULT_PLATFORM:-linux/amd64}

cleanup() {
  echo "Cleaning up docker environment..."
  docker-compose -f single-node.yml down --volumes
  docker volume rm single-node-keys-volume
}

trap cleanup EXIT INT TERM

VOL_EXISTS=$( docker volume ls --format '{{.Name}}' -f name=single-node-keys-volume)
[ -n "$VOL_EXISTS" ] || ./single-node-keys.sh
docker compose -f single-node.yml up --build
