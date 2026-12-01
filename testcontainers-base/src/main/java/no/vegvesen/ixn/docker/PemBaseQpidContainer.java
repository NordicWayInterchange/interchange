package no.vegvesen.ixn.docker;

import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Path;

import static no.vegvesen.ixn.docker.QpidContainer.*;

public class PemBaseQpidContainer extends GenericContainer<PemBaseQpidContainer> {

    private final Path configPathFromClasspath;
    private final Path keysBasePath;
    private final String keyPem;
    private final String certPem;
    private final String caPem;
    private final String vHostName;

    public PemBaseQpidContainer(DockerImageName dockerImageName,
                                Path configPathFromClasspath,
                                Path keysBasePath,
                                String keyPem,
                                String certPem,
                                String caPem,
                                String vHostName) {
        super(dockerImageName);
        this.configPathFromClasspath = configPathFromClasspath;
        this.keysBasePath = keysBasePath;
        this.keyPem = keyPem;
        this.certPem = certPem;
        this.caPem = caPem;
        this.vHostName = vHostName;
        this.waitingFor(Wait.forLogMessage(".*BRK-1004.*\\n",1));
        this.withExposedPorts(AMQP_PORT,AMQPS_PORT,HTTP_PORT,HTTPS_PORT);
    }

    @Override
    protected void configure() {
        String configPathInContainer = "/qpid-broker-j/work-override/";
        String workConfigInContainer = "/qpid-broker-j/work/";
        this.withClasspathResourceMapping(configPathFromClasspath.toString(), configPathInContainer, BindMode.READ_ONLY);
        this.withFileSystemBind(keysBasePath.toString(),"/jks",BindMode.READ_ONLY);
        this.withEnv("KEY_PEM", "file:///jks/" + keyPem);
        this.withEnv("CERT_PEM", "file:///jks/" + certPem);
        this.withEnv("CA_PEM", "file:///jks/" + caPem);
        this.withEnv("INTERNAL_KEY_PEM", "file:///jks/" + keyPem);
        this.withEnv("INTERNAL_CERT_PEM", "file:///jks/" + certPem);
        this.withEnv("INTERNAL_CA_PEM", "file:///jks/" + caPem);
        this.withEnv("VHOST_FILE", workConfigInContainer + "default.json");
        this.withEnv("VHOST_NAME",vHostName);
        this.withEnv("GROUPS_FILE",workConfigInContainer + "groups");
    }



}
