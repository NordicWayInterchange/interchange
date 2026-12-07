# Docker Compose systemtest projects

This directory contains two Docker Compose projects for developers who want to
test code locally without depending on an external test environment:

- [`single-node/`](single-node/README.md) — a single interchange node (`a.interchangedomain.com`).
  Supports capabilities, local subscriptions, deliveries and private channels.
- [`clustered/`](clustered/README.md) — a federated two-node cluster
  (`a`/`b.bouvetinterchange.eu`). Supports capabilities, local subscriptions, subscriptions
  between nodes, deliveries and redirect subscriptions.

Each project has its own scripts, Docker Compose files and Keycloak realm exports, and neither
depends on files inside the other. Example JSON/message fixtures and Qpid broker overlay
configuration that are identical between the two projects live in the sibling
[`shared/`](shared/README.md) directory, referenced by both via relative paths, so the content
only needs to be maintained in one place.

To run either project, first build the Java project (`mvn clean package` in the repo root), then
`cd` into the relevant directory and run its main script (`./single-node-systemtest.sh` or
`./systemtest.sh`). See each project's own README for details.

## Admin-frontend

The Admin portal provides system administrators with a view of the system. It is currently read-only and is designed to help administrators monitor the system,
investigate issues, and gather the information needed to diagnose and resolve problems.

