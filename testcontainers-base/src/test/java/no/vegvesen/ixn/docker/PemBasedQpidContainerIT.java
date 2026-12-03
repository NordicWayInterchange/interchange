package no.vegvesen.ixn.docker;
import no.vegvesen.ixn.keys.generator.*;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
public class PemBasedQpidContainerIT {

    private static Logger logger = LoggerFactory.getLogger(PemBasedQpidContainerIT.class);
    private static String HOST_NAME = DockerBaseIT.getDockerHost();
    private static CaResponse response = DockerBaseIT.generateQpidKeys(HOST_NAME, "king_harald");

    @Container
    static PemBaseQpidContainer container = QpidDockerBaseIT.getQpidTestContainer(
            response,
            HOST_NAME,
            HOST_NAME,
            Path.of("pem-based-qpid"),
            Path.of("target/generated-keys")
    ).withLogConsumer(new Slf4jLogConsumer(logger));

    @Test
    public void foo() {
        assertThat(container).isNotNull();
    }


}
