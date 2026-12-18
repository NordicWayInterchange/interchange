package no.vegvesen.ixn.federation;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class RoutingConfigurerEntrypointIT {

    private static final DockerImageName BASH_IMAGE = DockerImageName.parse("bash:5.2-alpine3.20");
    private static final String FAKE_JAVA = "#!/bin/sh\nprintf '<%s>\\n' \"$@\"\n";

    @Test
    void passesEnvironmentPasswordAsSystemProperty() throws Exception {
        Container.ExecResult result = runEntrypoint("POSTGRES_PASSWORD=legacy password");

        assertThat(result.getExitCode()).isZero();
        assertThat(result.getStdout()).contains("<-Dspring.datasource.password=legacy password>");
    }

    @Test
    void leavesPasswordOutOfArgumentsWhenUsingConfigTree() throws Exception {
        Container.ExecResult result = runEntrypoint(
                "SPRING_CONFIG_IMPORT=configtree:/run/secrets/routing-configurer-database/");

        assertThat(result.getExitCode()).isZero();
        assertThat(result.getStdout()).doesNotContain("spring.datasource.password");
    }

    @Test
    void failsWhenNoPasswordSourceIsConfigured() throws Exception {
        Container.ExecResult result = runEntrypoint();

        assertThat(result.getExitCode()).isEqualTo(1);
        assertThat(result.getStderr())
                .contains("Either POSTGRES_PASSWORD or SPRING_CONFIG_IMPORT must be configured");
    }

    private Container.ExecResult runEntrypoint(String... passwordEnvironment) throws Exception {
        Path entrypoint = Path.of(System.getProperty("user.dir"), "entrypoint.sh");
        try (GenericContainer<?> container = new GenericContainer<>(BASH_IMAGE)
                .withCommand("sleep", "30")
                .withEnv("PATH", "/test-bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
                .withEnv("POSTGRES_URI", "jdbc:postgresql://database/interchange")
                .withEnv("POSTGRES_USER", "federation")
                .withEnv("BASE_URL", "https://qpid-http")
                .withEnv("BROKER_EXTERNAL_NAME", "broker")
                .withEnv("TRUST_STORE", "/tls/truststore.jks")
                .withEnv("TRUST_STORE_PASSWORD", "trust-password")
                .withEnv("KEY_STORE", "/tls/keystore.p12")
                .withEnv("KEY_STORE_PASSWORD", "key-password")
                .withEnv("SERVER_NAME", "node.example.com")
                .withCopyToContainer(MountableFile.forHostPath(entrypoint), "/entrypoint.sh")
                .withCopyToContainer(Transferable.of(FAKE_JAVA, 0777), "/test-bin/java")) {
            container.start();

            String[] command = new String[passwordEnvironment.length + 3];
            command[0] = "env";
            System.arraycopy(passwordEnvironment, 0, command, 1, passwordEnvironment.length);
            command[command.length - 2] = "bash";
            command[command.length - 1] = "/entrypoint.sh";
            return container.execInContainer(command);
        }
    }
}
