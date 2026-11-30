# Send and receive a test message

The script handles capability, subscription, and delivery setup, starts a
receiver in the background, and sends your message.

## 1. Start the demo

With Docker running, open a terminal at the repository root:

```bash
cd demo/single-node
./single-node.sh
```

Wait for the services to start and leave this terminal open.
On macOS, install the required tools once if needed: `brew install jq coreutils`.

## 2. Run the test

Open a second terminal at the repository root:

```bash
cd demo/single-node
../../service-provider-client/message-smoke-test.sh
```

**Press Enter at each prompt** to use the example files and settings.
The script walks through:

```text
1. Make capability
2. Make subscription
3. Make delivery
4. Send / receive

SUCCESS: your message was sent and received.
```

Seeing `a_service_provider_client.sh -> a_service_provider_client.sh` is normal:
the same actor sends and receives in this example.
The receiver stops automatically when the script finishes or you press Ctrl+C.
Do not run another listener on the same subscription during the test.

## 3. Send another message

Edit `messageText` in `message_king_olav.json`, leaving the other fields unchanged:

```json
"messageText": "Hello from my second test"
```

Run the same command again. **Using saved setup** means you do not need to
create the capability, subscription, or delivery again. Press Enter to send
the default message file, or enter another JSON filename.

Use a file containing one message with `messageText`. The script sends a copy
with a unique marker so it can recognise the received message; your file is
unchanged. Binary files are not supported.

To use different settings, or after resetting the database, choose a new setup name:

```bash
../../service-provider-client/message-smoke-test.sh my-new-test
```

## If something fails

Open the log file printed by the error. Setup and logs are saved under
`.message-smoke-test/default/` (or the setup name you chose).

**`Invalid remote URI: amqps://`** means the delivery's broker hostname is empty,
not that your message is wrong. From `demo/single-node`, inspect the delivery:

```bash
delivery_id=$(jq -er '.deliveries[0].id' .message-smoke-test/default/deliveries.json)
./a_service_provider_client.sh deliveries get "$delivery_id"
```

The endpoint should have a `host` such as `a.qpid.interchangedomain.com` and a
non-empty `target`. The script currently prints `Ready` when an endpoint exists,
even if its host is empty. Check the routing-configurer logs before retrying:

```bash
docker compose -f single-node.yml logs --tail=100 a-routing-configurer
```

**No message received?** Check `send.log` and `receive.log` in the run directory
shown by the script. Make sure no other listener is consuming the subscription.
For slow startup, allow more time:

```bash
TIMEOUT_SECONDS=300 ../../service-provider-client/message-smoke-test.sh
```
