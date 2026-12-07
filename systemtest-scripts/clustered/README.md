# Clustered systemtest

This is a self-contained Docker Compose project for developers who want to test a federated
(clustered) setup of two interchange nodes locally, without depending on an external test
environment or on the `single-node` systemtest project.

It uses a dummy DNS server (`fake-dns-server`) for lookup in the cluster, a test PKI, and two
complete interchanges, `a` and `b` (domain `bouvetinterchange.eu`). These are run on an internal
network (`testing_net`), but at the moment they exist on the same network, so linking between
services and dns names are necessary.

Supported functionality:
- Capabilities
- Local subscriptions
- Subscriptions between nodes
- Deliveries
- Redirect subscriptions

To run the project make sure you have built the Java project (`mvn clean package` in the repo
root), then run `./systemtest.sh` from this directory.

If you encounter any problems starting the project, try doing either a hard prune of Docker,
(`docker container prune -f; docker network prune -f; docker volume prune -f` WARNING: the
command will remove all containers, networks and volumes in Docker) if you don't have
any containers, network or volumes you want to keep on the Docker host, or remove any
conflicting items using `docker container/volume/network rm`.

There are scripts to run the service provider client for `a` and `b`
(`a_service_provider_client.sh` and `b_service_provider_client.sh`, respectively), and a script
to run the napcore client for `a` (`a_nap_client.sh`).
Example JSON input files (capabilities, local subscriptions, subscriptions between nodes,
deliveries, redirect subscriptions) are supplied in the `json` directory, and example messages in
the `messages` directory.

## Napcore testing

We also have a test instance of Napcore frontend for node `a`.
To run the project together with the napcore frontend, use the `systemtest-napcore.sh` script.

## Files

- `systemtest.sh` / `systemtest.yml` — main two-node (`a` + `b`) stack (onboard, napcore, admin,
  neighbour, routing, message-collector, Qpid, for both nodes).
- `systemtest-napcore.sh` / `systemtest-napcore.yml` — adds the napcore frontend and Keycloak for
  node `a` on top of the main stack.
- `systemtest-keys.sh` / `systemtest-keys.json` — generates the PKI used by the stack.
- `a.bouvetinterchange.eu-realm.json` — Keycloak realm export imported on startup (napcore).
- `qpid/a`, `qpid/b` — Qpid Broker-J overlay configuration (`config.json`, `groups`,
  `vhost.json`) for nodes `a` and `b`.
- `a_service_provider_client.sh` / `b_service_provider_client.sh` — runs the
  `service-provider-client` CLI against node `a` / `b`.
- `a_nap_client.sh` — runs the `napcore-rest-client` CLI against node `a`.
- `json/`, `messages/` — example request bodies and messages for manual testing.
- `backup_keycloak.sh` — utility to interactively update a Keycloak realm export file.

