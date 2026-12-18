#!/bin/bash -eu

echo "ENTRYPOINT - connecting to PGSQL server ${POSTGRES_URI}"

LOG_LEVELS=${LOG_LEVELS:-" "}

DATASOURCE_PASSWORD_ARGUMENT=()
if [[ -v POSTGRES_PASSWORD ]]; then
    DATASOURCE_PASSWORD_ARGUMENT=("-Dspring.datasource.password=${POSTGRES_PASSWORD}")
elif [[ -z "${SPRING_CONFIG_IMPORT:-}" ]]; then
    echo "Either POSTGRES_PASSWORD or SPRING_CONFIG_IMPORT must be configured" >&2
    exit 1
fi

java -Dspring.datasource.url=${POSTGRES_URI} \
     -Dspring.datasource.username=${POSTGRES_USER} \
     "${DATASOURCE_PASSWORD_ARGUMENT[@]}" \
     -Drouting-configurer.baseUrl=${BASE_URL} \
     -Drouting-configurer.vhost=${BROKER_EXTERNAL_NAME} \
     -Dspring.ssl.bundle.jks.qpid-client.truststore.location=${TRUST_STORE} \
     -Dspring.ssl.bundle.jks.qpid-client.truststore.password=${TRUST_STORE_PASSWORD} \
     -Dspring.ssl.bundle.jks.qpid-client.keystore.location=${KEY_STORE} \
     -Dspring.ssl.bundle.jks.qpid-client.keystore.password=${KEY_STORE_PASSWORD} \
     -Dinterchange.node-provider.brokerExternalName=${BROKER_EXTERNAL_NAME} \
     -Dinterchange.node-provider.name=${SERVER_NAME} \
     ${LOG_LEVELS} \
     -jar routing-configurer.jar
