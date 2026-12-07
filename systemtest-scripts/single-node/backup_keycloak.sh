#!/bin/bash

if [[ $# -ne 1 ]] 
then
    echo "Usage: $0 <realm>"
    exit 1
fi
# --- Configuration ---
REALM=$1
REALM_FILE="./${REALM}-realm.json"
EXPORT_DIR="$PWD/export"
VOLUME_NAME="keycloak-db-data"
CONTAINER_NAME="keycloak-dev"

mkdir -p "$EXPORT_DIR"

echo "Cleaning up old data volume..."
docker volume rm $VOLUME_NAME 2>/dev/null || true

echo "Starting Keycloak..."
docker run -d \
  --rm \
  --name $CONTAINER_NAME \
  -e KEYCLOAK_ADMIN=admin \
  -e KEYCLOAK_ADMIN_PASSWORD=admin \
  -v "$PWD/$REALM_FILE:/opt/keycloak/data/import/realm.json" \
  -v $VOLUME_NAME:/opt/keycloak/data \
  -p 8080:8080 \
  quay.io/keycloak/keycloak:26.8.1 \
  start-dev --import-realm

echo "✓ Running at http://localhost:8080/admin"
echo "Username: admin | Password: admin"
echo ""
read -p "Press Enter when you have finished making changes in the UI..."

echo "Stopping server to release DB lock..."
docker stop $CONTAINER_NAME

echo "Exporting realm to file..."
docker run --rm \
  -v $VOLUME_NAME:/opt/keycloak/data \
  -v "$EXPORT_DIR:/tmp/export" \
  quay.io/keycloak/keycloak:26.8.1 \
  export --users realm_file \
        --dir /tmp/export \
        --realm ${REALM}

cp "$EXPORT_DIR/${REALM_FILE}" "$REALM_FILE"
echo "✓ Local $REALM_FILE has been updated."

rm -r "$EXPORT_DIR"
echo "Done!"

