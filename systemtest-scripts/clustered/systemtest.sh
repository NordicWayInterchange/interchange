#!/bin/bash 
set -euo pipefail


VOLUME_NAME=systemtest-keys-volume

cleanup() {
  echo "Cleaning up docker environment..."
  docker-compose -f systemtest.yml down --volumes
  docker volume rm $VOLUME_NAME
}

trap cleanup EXIT INT TERM

#Set environment variable to choose what docker image tag to use in the test
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
export BRANCH_TAG="${BRANCH//[^a-zA-Z_0-9]/_}"

export JAR_VERSION=$(mvn -f ../.. org.apache.maven.plugins:maven-help-plugin:evaluate -Dexpression=project.version -q -DforceStdout)
echo "Running system test on branch $BRANCH with tag $BRANCH_TAG, jar version $JAR_VERSION"
docker build ../../service-provider-client -t service_provider_client --build-arg JAR_VERSION=$JAR_VERSION
docker build ../../napcore-rest-client -t napcore_rest_client --build-arg JAR_VERSION=$JAR_VERSION
docker build ../../keys-generator -t keys-generator --build-arg JAR_VERSION=$JAR_VERSION
VOL_EXISTS=$( docker volume ls --format '{{.Name}}' -f name=${VOLUME_NAME})
[ -n "$VOL_EXISTS" ] || ./systemtest-keys.sh
docker compose -f systemtest.yml build --build-arg JAR_VERSION=$JAR_VERSION && docker compose -f systemtest.yml up
