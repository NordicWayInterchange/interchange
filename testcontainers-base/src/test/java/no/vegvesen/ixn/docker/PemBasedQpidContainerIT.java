package no.vegvesen.ixn.docker;
import no.vegvesen.ixn.keys.generator.CARequest;
import no.vegvesen.ixn.keys.generator.CaResponse;
import no.vegvesen.ixn.keys.generator.ClusterKeyGenerator;
import no.vegvesen.ixn.keys.generator.HostRequest;
import org.bouncycastle.cert.CertIOException;
import org.bouncycastle.operator.OperatorCreationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.SignatureException;
import java.security.cert.CertificateException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
public class PemBasedQpidContainerIT {

    private static Logger logger = LoggerFactory.getLogger(PemBasedQpidContainerIT.class);
    private static String HOST_NAME = DockerBaseIT.getDockerHost();
    private static CaResponse response;


    static {
        try {
            response = ClusterKeyGenerator.generate(
                        new CARequest(
                                "ca." + HOST_NAME,
                                "NO",
                                List.of(),
                                List.of(new HostRequest(
                                        HOST_NAME
                                )),
                                List.of()
                        )
                );
        } catch (CertificateException e) {
            throw new RuntimeException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        } catch (SignatureException e) {
            throw new RuntimeException(e);
        } catch (OperatorCreationException e) {
            throw new RuntimeException(e);
        } catch (InvalidKeyException e) {
            throw new RuntimeException(e);
        } catch (NoSuchProviderException e) {
            throw new RuntimeException(e);
        } catch (CertIOException e) {
            throw new RuntimeException(e);
        }
    }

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
