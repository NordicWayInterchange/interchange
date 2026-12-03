package no.vegvesen.ixn.docker;

import no.vegvesen.ixn.keys.generator.*;
import no.vegvesen.ixn.keys.generator.ClusterKeyGenerator.CaStore;
import no.vegvesen.ixn.keys.generator.ClusterKeyGenerator.CaStores;
import no.vegvesen.ixn.keys.generator.ClusterKeyGenerator.ClientStore;
import no.vegvesen.ixn.ssl.KeystoreDetails;
import no.vegvesen.ixn.ssl.KeystoreType;
import no.vegvesen.ixn.ssl.SSLContextFactory;
import org.bouncycastle.cert.CertIOException;
import org.bouncycastle.operator.OperatorCreationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.utility.DockerImageName;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static no.vegvesen.ixn.keys.generator.ClusterKeyGenerator.*;

public class QpidDockerBaseIT extends DockerBaseIT {

	private static final String fullImageName = "apache/qpid-broker-j:10.0.1-alpine";
	private static Logger logger = LoggerFactory.getLogger(QpidDockerBaseIT.class);

	public static QpidContainer getQpidTestContainer(CaStores stores, String vhostName, String hostname, Path configPath) {
		Stream<HostStore> stream = stores.hostStores().stream();
		HostStore hostStore = getHostStore(hostname, stream);
		CaStore caStore = stores.trustStore();
		String keystoreName = hostStore.path().getFileName().toString();
		String keystorePassword = hostStore.password();
		String truststoreName = caStore.truststoreName().getFileName().toString();
		String truststorePassword = caStore.truststorePassword();
        DockerImageName imageName = DockerImageName.parse(fullImageName);
        return new QpidContainer(
                imageName,
                configPath,
				caStore.truststoreName().getParent(),
				keystoreName,
				keystorePassword,
				truststoreName,
				truststorePassword,
				vhostName);
	}


	public static PemBaseQpidContainer getQpidTestContainer(CaResponse internalCa, String vhostName, String hostname, Path configPath, Path keysPath) {

		if (! Files.exists(keysPath)) {
            try {
                Files.createDirectory(keysPath);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
		Stream<HostResponse> hostResponses = internalCa.hostResponses().stream();
		HostResponse hostResponse = getHostResponse(hostname, hostResponses);
		//the internalCa hostResponse passed in is the top CA
		String hostKeyFileName = hostResponse.host() + ".key.pem";
		String hostCertFileName = hostResponse.host() + ".crt.pem";
        try {
			saveCert(hostResponse.keyDetails().certificate(),Files.newBufferedWriter(keysPath.resolve(hostCertFileName)));
			saveKey(hostResponse.keyDetails().keyPair().getPrivate(),Files.newBufferedWriter(keysPath.resolve(hostKeyFileName)));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
		String topCaCertFileName = internalCa.name() + ".pem";
		try {
	        saveCert(internalCa.details().certificate(),Files.newBufferedWriter(keysPath.resolve(topCaCertFileName)));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
		DockerImageName imageName = DockerImageName.parse(fullImageName);
		return new PemBaseQpidContainer(
				imageName,
				configPath,
				keysPath,
				hostKeyFileName,
				hostCertFileName,
				topCaCertFileName,
				vhostName
		);
    }



	public static CaStores generateStores(Path outputPath, String ca, String server, String ... serviceProviders) {
        try {
            Files.createDirectories(outputPath);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        List<ClientRequest> clientRequests = new ArrayList<>();
		for (String serviceProvider : serviceProviders) {
			clientRequests.add(new ClientRequest(serviceProvider,"NO", serviceProvider + "@" + server));
		}
		CARequest request = new CARequest(
				ca,
				"NO",
				List.of(),
				List.of(new HostRequest(
						server
				)),
				clientRequests
		);
		CaResponse response;
		try {
            response = generate(request);
        } catch (CertificateException | NoSuchAlgorithmException | SignatureException | OperatorCreationException |
				 InvalidKeyException | NoSuchProviderException | CertIOException e) {
            throw new RuntimeException(e);
        }
        CaStores stores;
		try {
            stores = store(response,outputPath, PasswordGenerator.staticPassword("password"));
        } catch (IOException | CertificateException | KeyStoreException | NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
		return stores;
    }


	public static SSLContext sslClientContext(CaStores stores, String serviceProviderName) {
        ClientStore clientStore = getClientStore(serviceProviderName, stores.clientStores().stream());
		CaStore caStore = stores.trustStore();
		return SSLContextFactory.sslContextFromKeyAndTrustStores(
				new KeystoreDetails(
						clientStore.path().toString(),
						clientStore.password(),
						KeystoreType.PKCS12
				),
				new KeystoreDetails(
						caStore.truststoreName().toString(),
						caStore.truststorePassword(),
						KeystoreType.JKS
				)
		);
	}

	public static SSLContext sslClientContext(CaResponse externalCa, String serviceProviderName) {
		ClientResponse clientResponse = getClientResponse(serviceProviderName,externalCa.clientResponses().stream());
		KeyStore keyStore;
		try {
            keyStore = newKeyStore(serviceProviderName, "", clientResponse.clientDetails().certificateChain(), clientResponse.clientDetails().keyPair().getPrivate());
        } catch (KeyStoreException | IOException | NoSuchAlgorithmException | CertificateException e) {
            throw new RuntimeException(e);
        }
        KeyStore trustStore;
		try {
            trustStore = ClusterKeyGenerator.newTrustStore(externalCa.details().certificate(), externalCa.name());
        } catch (KeyStoreException | IOException | NoSuchAlgorithmException | CertificateException e) {
            throw new RuntimeException(e);
        }
        return SSLContextFactory.newSSLContext(keyStore,"",trustStore);

    }

	public static SSLContext sslServerContext(CaStores stores, String hostName) {
		HostStore hostStore = getHostStore(hostName, stores.hostStores().stream());
		CaStore trustStore = stores.trustStore();
		return SSLContextFactory.sslContextFromKeyAndTrustStores(
				new KeystoreDetails(
						hostStore.path().toString(),
						hostStore.password(),
						KeystoreType.PKCS12
				),
				new KeystoreDetails(
						trustStore.truststoreName().toString(),
						trustStore.truststorePassword(),
						KeystoreType.JKS
				)
		);
	}

}