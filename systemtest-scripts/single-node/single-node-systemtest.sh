#!/bin/bash -eu
set -euo pipefail


VOLUME_NAME=single-node-systemtest-keys-volume

cleanup() {
  echo "Cleaning up docker environment..."
  docker-compose -f single-node-systemtest.yml down --volumes
  docker volume rm $VOLUME_NAME
}

trap cleanup EXIT INT TERM

BRANCH="$(git rev-parse --abbrev-ref HEAD)"
export BRANCH_TAG="${BRANCH//[^a-zA-Z_0-9]/_}"
export JAR_VERSION=$(mvn -f ../.. org.apache.maven.plugins:maven-help-plugin:evaluate -Dexpression=project.version -q -DforceStdout)
echo "Running system test on branch $BRANCH with tag $BRANCH_TAG, jar version $JAR_VERSION"
docker build ../../service-provider-client -t onboard_rest_client --build-arg JAR_VERSION=$JAR_VERSION
docker build ../../napcore-rest-client -t napcore_rest_client --build-arg JAR_VERSION=$JAR_VERSION
docker build ../../admin-frontend -t admin_frontend --build-arg JAR_VERSION=$JAR_VERSION
docker build ../../keys-generator -t keys-generator --build-arg JAR_VERSION=$JAR_VERSION
VOL_EXISTS=$( docker volume ls --format '{{.Name}}' | grep -x "${VOLUME_NAME}" || true)
[ -n "$VOL_EXISTS" ] || ./single-node-systemtest-keys.sh
docker compose -f single-node-systemtest.yml build --build-arg JAR_VERSION=$JAR_VERSION && docker compose -f single-node-systemtest.yml up
