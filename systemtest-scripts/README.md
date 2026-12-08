# Docker Compose systemtest scripts

This directory contains a couple of Docker Compose project for developers that wants to test code locally 
without depending on an external test environment.

## Systemtest clustered script

It uses a dummy DNS server (fake-dns-server) for lookup in the cluster, a test PKI, and two 
complete interchanges, a and b. These are run on an internal network (testing_net), but at the 
moment they exist on the same network, so linking between services and dns names are necessary.

To run the project make sure you have built the Java project (`mvn clean package` in the parent 
directory), then use the `systemtest.sh`.

If you encounter any problems starting the project, try doing either a hard prune of Docker,
(`docker container prune -f; docker network prune -f; docker volume prune -f` WARNING: the 
command will remove all containers, networks and volumes in Docker) if you don't have
any containers, network or volumes you want to keep on the Docker host, or remove any 
conflicting items using `docker container/volume/network rm`.

There are scripts to run the service provider client for a and b (`a_service_provider_client.sh` and `b_service_provider_client.sh`, respectively)
Example json input files are supplied in the `json` directory.

### Send/receive smoke test

These smoke test scripts drive the already-running docker-compose environment through its CLI
clients; they do not start the environment themselves. **Start the environment first, in its own
terminal, and leave it running** (`./systemtest.sh` for the clustered setup, or
`./single-node-systemtest.sh` for the single node setup described below), wait until all services
have started, then run the smoke test from a second terminal. Both environments create a Docker
network named `systemtest-scripts_testing_net`, so only one of them can be running at a time; if a
smoke test script fails immediately with `Docker network 'systemtest-scripts_testing_net' not
found`, it means no environment is currently running — start the appropriate one first.

With the systemtest environment running, `message-send-receive-systemtest.sh` creates a capability, subscription and delivery,
sends one message, checks that it is received, and deletes what it created:

```bash
./message-send-receive-systemtest.sh                                                 # default message and actor a
./message-send-receive-systemtest.sh smoke-test-json-template/my_message.json        # your own message file
SENDER=./a_service_provider_client.sh RECEIVER=./b_service_provider_client.sh ./message-send-receive-systemtest.sh
```

Requires `docker` and `jq`. Logs are saved under `.message-smoke-test/run.*/`. Set `TIMEOUT_SECONDS` to allow more time per step (default 120).
The capability/message JSON templates used by both smoke test scripts live in `smoke-test-json-template/`.

For the single node environment, use `message-send-receive-single-node-systemtest.sh` (same arguments). It keeps the
capability, subscription and delivery it creates. With the default Keycloak login, they belong to
`a.interchangedomain.com.nap.king_olav@slottet.no`, the common name shown on the portal home page.
Find them under My capabilities, Subscriptions and Deliveries in the portal, or under that
service provider in the admin portal. Each run uses its own selector so its subscription can receive
its message independently of previous runs.

The test certificate is generated when the single-node keys volume is created. If the stack was
started before this certificate was added, stop `single-node-systemtest.sh` and start it again to
regenerate the keys. Stopping the script also removes the test containers and volumes, including
their data.

## Portal testing - systemtest

We also have a test instance of portal.
To actually run the project, use the `systemtest-napcore.sh` script.

## Single node test

The `single-node-systemtest.sh` runs a single node of the cluster, and thus demands a bit less resources to run. Like the `systemtest.sh`
script, this uses the jar files built locally by Maven. It also runs both portal and admin as a part of the cluster.


## Admin-frontend

The Admin portal provides system administrators with a view of the system. It is currently read-only and is designed to help administrators monitor the system,
investigate issues, and gather the information needed to diagnose and resolve problems.
