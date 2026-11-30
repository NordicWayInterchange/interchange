# Service Provider Client

This is a command-line client meant to be used to interact with the interchange. The command can be used from both Windows and Linux 
command lines, but the following documentation assumes bash or zsh shells. 

The actual client requires Java 21 installed to run.

## Command alias

For easier execution of the command, add the line below to your .bashrc or .bash_aliases file:
```alias serviceproviderclient='java -jar <absolute-path-to-jar>/service-provider-client-1.0.33-SNAPSHOT.jar'```

For some more help on bash and aliases, see [W3Scools tutorial on Bash alias](https://www.w3schools.com/bash/bash_alias.php)


For help with any subcommand, type ```serviceprovicerclient <command> --help```

## Auto-completion
This tool supports auto-completion in bash and zsh. To use, first create a completion 
file using the command ```java -cp service-provider-client-1.0.33-SNAPSHOT.jar picocli.AutoComplete no.vegvesen.ixn.federation.serviceproviderclient.ServiceProviderClientApplication```
The new file will be created in the folder the command is called from.

The auto-completion file assumes the name of the command is ```serviceproviderclient```, as in the alias shown above.

Then 
```. <path to completion file>``` (notice the dot in the beginning). This will create an alias for the serviceproviderclient
command, and give autocomplete for the different switches and subcommands when pressing tab twice in the shell.


## Generating keys

In order to generate the key and trust stores for using the Interchange, you have to generate keys and certificate in the portal.
Enter the country code and the organisation name, and click "Generate certificate". This will start the download of three files.
Move these three files to a known location, and you can use these with the service provider client by using the ```--cacert=root...crt.pem```, 
``--cert=chain...crt.pem`` and ``--key=...key.pem`` arguments. 

## Tip

The command has a few options that will rarely change, like the keystore and truststore locations and passwords.
This can be either added to the alias (but that will make the password visible when running ```alias```), or, even better
use an "at-file", a file with the switches you want to have a default value on one line.
In the case of using an at-file, the alias would be
```alias serviceproviderclient='java -jar <absolute-path-to-jar>/service-provider-client-1.0.33-SNAPSHOT.jar' @<path-to-my-at-file>```,
and you could have settings in the file, for example
```--user=myUser --key=/path/to/my/key.pem ...```

## Quick send/receive scenario

See the [step-by-step guide](MESSAGE-SMOKE-TEST.md) for a complete example,
reusing setup, and troubleshooting send/receive failures.

From `service-provider-client`, just run:

```bash
./message-smoke-test.sh
```

It asks for the directory where you normally use
`./a_service_provider_client.sh` (defaults to `demo/single-node`).
It uses that same Docker wrapper, with its
existing actor, certificates, network, and server settings. No JAR paths,
argument files, or environment exports are needed.

The demo wrapper automatically uses the published `linux/amd64` image, including
on Apple Silicon Macs through Docker's emulation.

```bash
# You can also start directly from your usual client directory:
cd demo/single-node
bash ../../service-provider-client/message-smoke-test.sh
```

Or, from `systemtest-scripts`, run
`bash ../service-provider-client/message-smoke-test.sh`.

The wizard walks you through:

```text
=== Service provider: send / receive ===
Sender client script [./a_service_provider_client.sh]:
Receiver client script (Enter for the same actor) [./a_service_provider_client.sh]:

1. Make capability
Capability JSON file (relative to this directory) [cap_king_olav_denm_no.json]:

2. Make subscription
Message selector [messageType = 'DENM' AND originatingCountry = 'NO']:

3. Make delivery
  Waiting for routing...
  Ready.

4. Send / receive
Message JSON file [message_king_olav.json]:
  Starting receiver in the background...
  Sending your message...

SUCCESS: your message was sent and received.
```

Press Enter to accept a default, or type your file/selector. For a receiver on
node B, enter `./b_service_provider_client.sh` when prompted. Capability setup
comes first because routing needs it before the delivery can become ready.

Run the same command again: it reuses the clients, selector, and resource IDs
and asks only for another message file. To try different settings, give the
scenario a name:

```bash
bash ../../service-provider-client/message-smoke-test.sh another-scenario
```

Requires the running demo/systemtest environment, `jq`, and GNU `timeout`
(`brew install coreutils jq` on macOS). The existing Docker wrappers remain
interactive when used manually; the wizard disables the TTY and tracks its
containers so it can stop the receiver on success, failure, or Ctrl+C.

Keep the capability JSON inside the current directory (or a subdirectory);
the wrapper mounts this directory at `/work`. Its `name` and the message
`userId` must match the sender. The selector and message headers must match the
capability. Use **one message with `messageText`**; binary files are not supported.
The wizard copies the message and appends a unique marker to its text, then
compares the received body. Your original file is unchanged.

Setup, logs, and received payloads are saved under
`.message-smoke-test/<scenario>/`, which is ignored by Git. Server resources
are kept for reuse. Use a new scenario after a database reset or deleting
resources. Do not run another consumer on the same subscription: it could
receive your message instead. Commands and waits time out after 120 seconds
(override with `TIMEOUT_SECONDS=300 bash ...`).

If a process is forcibly killed, remove that scenario's `.lock` directory only
after confirming no run is still active.
