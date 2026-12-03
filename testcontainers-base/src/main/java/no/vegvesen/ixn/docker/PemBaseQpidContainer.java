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
        String keysInContainer = "/jks/";
        this.withFileSystemBind(keysBasePath.toString(), keysInContainer,BindMode.READ_ONLY);
        String fileUrlBase = "file://" + keysInContainer;
        this.withEnv("KEY_PEM", fileUrlBase + keyPem);
        this.withEnv("CERT_PEM", fileUrlBase + certPem);
        this.withEnv("CA_PEM", fileUrlBase + caPem);
        this.withEnv("INTERNAL_KEY_PEM", fileUrlBase + keyPem);
        this.withEnv("INTERNAL_CERT_PEM", fileUrlBase + certPem);
        this.withEnv("INTERNAL_CA_PEM", fileUrlBase + caPem);
        this.withEnv("VHOST_FILE", workConfigInContainer + "default.json");
        this.withEnv("VHOST_NAME",vHostName);
        this.withEnv("GROUPS_FILE",workConfigInContainer + "groups");
    }
    public String getAmqpsUrl() {
        return String.format("amqps://%s:%d",getHost(),getMappedPort(AMQPS_PORT));
    }

    public String getHttpUrl() {
        return String.format("http://%s:%d",getHost(),getMappedPort(HTTP_PORT));
    }
}
