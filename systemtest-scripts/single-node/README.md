# Single-node systemtest

This is a Docker Compose project for developers who want to test a single
interchange node (`a.interchangedomain.com`) locally, without depending on an external test
environment or on the `clustered` systemtest project. It shares example fixtures and Qpid
overlay configuration with `clustered/` via the sibling [`../shared/`](../shared/README.md)
directory.

It uses a dummy DNS server (`fake-dns-server`), a test PKI, and a single, complete interchange
node, `a`, including onboard-server, napcore-server, admin-server, neighbour-server,
routing-configurer, neighbour-discoverer, message-collector, a Qpid broker and a Keycloak
instance. These are run on an internal Docker network (`testing_net`).

Supported functionality:
- Capabilities
- Local subscriptions
- Deliveries
- Private channels

To run the project make sure you have built the Java project (`mvn clean package` in the repo
root), then run `./single-node-systemtest.sh` from this directory.

If you encounter any problems starting the project, try doing either a hard prune of Docker,
(`docker container prune -f; docker network prune -f; docker volume prune -f` WARNING: the
command will remove all containers, networks and volumes in Docker) if you don't have
any containers, network or volumes you want to keep on the Docker host, or remove any
conflicting items using `docker container/volume/network rm`.

There is a script to run the service provider client for node `a`, `a_service_provider_client.sh`.
Example JSON input files (capabilities, local subscriptions, deliveries, private channels) are
supplied in [`../shared/json`](../shared/README.md), and example messages in
`../shared/messages`. `a_service_provider_client.sh` bind-mounts these into the client container
so they can still be referenced as `json/<file>.json` / `messages/<file>.json`.

## Admin-only variant

`single-node-systemtest-admin.sh` runs a lighter variant of the single node stack, without the
napcore server/client, intended for testing the admin portal (`admin-frontend`) in isolation.

## Files

- `single-node-systemtest.sh` / `single-node-systemtest.yml` — main single-node stack (onboard,
  napcore, admin, neighbour, routing, message-collector, Qpid, Keycloak).
- `single-node-systemtest-admin.sh` / `single-node-systemtest-admin.yml` — admin-only variant.
- `single-node-systemtest-keys.sh` / `single-node-systemtest-keys.json` — generates the PKI used
  by the main stack.
- `single-node-systemtest-keys-admin.sh` / `single-node-systemtest-keys-admin.json` — generates
  the PKI used by the admin-only variant.
- `single-node-systemtest.json` / `single-node-systemtest-admin.json` — CSR/CA request templates
  used by `csr-generator`/`keys-generator` tooling.
- `a.interchangedomain.com-realm.json` / `a-admin.interchangedomain.com-realm.json` — Keycloak
  realm exports imported on startup.
- `qpid/single-node-systemtest`, `qpid/single-node-systemtest-admin` (under
  [`../shared/`](../shared/README.md)) — Qpid Broker-J overlay configuration (`config.json`,
  `groups`, `vhost.json`) for the respective stacks.
- `a_service_provider_client.sh` — runs the `service-provider-client` CLI against node `a`.
- `backup_keycloak.sh` — utility to interactively update a Keycloak realm export file.

See [`../shared/README.md`](../shared/README.md) for the `json/` and `messages/` example fixtures
shared with the `clustered/` project.


