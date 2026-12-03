package no.vegvesen.ixn;

import no.vegvesen.ixn.docker.PemBaseQpidContainer;
import no.vegvesen.ixn.docker.QpidContainer;
import no.vegvesen.ixn.docker.QpidDockerBaseIT;
import no.vegvesen.ixn.keys.generator.CaResponse;
import no.vegvesen.ixn.model.IllegalMessageException;
import no.vegvesen.ixn.shared.Constants;
import org.apache.qpid.jms.message.JmsMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import jakarta.jms.JMSException;

import javax.naming.NamingException;
import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static no.vegvesen.ixn.keys.generator.ClusterKeyGenerator.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
public class SourceSinkIT extends QpidDockerBaseIT {

	private static final Logger logger = LoggerFactory.getLogger(SourceSinkIT.class);
    private static String HOST_NAME = getDockerHost();
	private static final String SP_NAME = "king_harald";
    private static final CaResponse response = generateQpidKeys(HOST_NAME,SP_NAME);

    @Container
    public final PemBaseQpidContainer qpidContainer = getQpidTestContainer(
            response,
            HOST_NAME,
            HOST_NAME,
            Paths.get("qpid"),
            Path.of("target/generated-keys-"+SourceSinkIT.class.getName()))
            .withLogConsumer(new Slf4jLogConsumer(logger));

	private String Url;
	private SSLContext kingHaraldSSlContext;

	@BeforeEach
	public void setUp() {
		Url = qpidContainer.getAmqpsUrl();
		kingHaraldSSlContext = sslClientContext(response, SP_NAME);
	}

	@Test
	public void invalidDatexMessageThrowsError() throws JMSException, NamingException{
		System.out.println(qpidContainer.getHttpUrl());
        try (Source kingHaraldTestQueueSource = new Source(Url, "test-queue", kingHaraldSSlContext)) {
            kingHaraldTestQueueSource.start();
            JmsMessage fisk = kingHaraldTestQueueSource.createMessageBuilder()
                    .textMessage("fisk")
                    .userId("localhost")
                    .messageType(Constants.DATEX_2)
                    .publisherId("king_harald")
                    .publicationId("NO00001")
                    .publicationType("Obstruction")
                    .publisherName("publishername")
                    .protocolVersion("DATEX2;2.3")
                    .latitude(60.352374)
                    .longitude(13.334253)
                    .originatingCountry("SE")
                    .quadTreeTiles(",120002,")
                    .shardId(1)
                    .shardCount(1)
                    .timestamp(System.currentTimeMillis())
                    .build();
            kingHaraldTestQueueSource.sendNonPersistentMessage(fisk, 2000);
        }

		CountDownLatch latch = new CountDownLatch(1);
		boolean success;
        try (Sink kingHaraldTestQueueSink = new Sink(Url, "test-queue", kingHaraldSSlContext,message -> latch.countDown())) {
			kingHaraldTestQueueSink.start();
			success = latch.await(1,TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertThat(success).isTrue();

	}

	@Test
	public void explicitExpiryIsReceived() throws JMSException, NamingException {
        try (Source kingHaraldTestQueueSource = new Source(Url, "test-queue", kingHaraldSSlContext)) {
            kingHaraldTestQueueSource.start();
            assertThrows(IllegalMessageException.class, () -> kingHaraldTestQueueSource.createMessageBuilder()
                    .textMessage("fisk")
                    .userId("localhost")
                    .messageType(Constants.DATEX_2)
                    .publisherId("king_harald")
                    .publicationId("NO00001")
                    .publicationType("Obstruction")
                    .protocolVersion("DATEX2;2.3")
                    .latitude(60.352374)
                    .longitude(13.334253)
                    .originatingCountry("SE")
                    .quadTreeTiles(",120002,")
                    .shardId(1)
                    .shardCount(1)
                    .timestamp(System.currentTimeMillis())
                    .build());
        }

    }

	@Test
	public void expiredMessageIsNotDelivered() throws JMSException, NamingException, InterruptedException {
        try (Source kingHaraldTestQueueSource = new Source(Url, "test-queue", kingHaraldSSlContext)) {
            kingHaraldTestQueueSource.start();
            JmsMessage fisk = kingHaraldTestQueueSource.createMessageBuilder()
                    .textMessage("fisk")
                    .userId("localhost")
                    .messageType(Constants.DATEX_2)
                    .publisherId("king_harald")
                    .publicationId("NO00001")
                    .publicationType("Obstruction")
                    .publisherName("publishername")
                    .protocolVersion("DATEX2;2.3")
                    .latitude(60.352374)
                    .longitude(13.334253)
                    .originatingCountry("SE")
                    .quadTreeTiles(",120002,")
                    .shardId(1)
                    .shardCount(1)
                    .timestamp(System.currentTimeMillis())
                    .build();
            kingHaraldTestQueueSource.sendNonPersistentMessage(fisk, 200);
        }

        Thread.sleep(1000);

		CountDownLatch latch = new CountDownLatch(1);
		boolean success;
		try (Sink kingHaraldTestQueueSink = new Sink(Url, "test-queue", kingHaraldSSlContext, message -> latch.countDown())) {
			kingHaraldTestQueueSink.start();
            success = latch.await(1, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
		assertThat(success).isFalse();
	}

	@Test
	public void queueMaxTtlIsRespected() throws JMSException, NamingException, InterruptedException {
        try (Source kingHaraldTestQueueSource = new Source(Url, "expiry-queue", kingHaraldSSlContext)) {
            kingHaraldTestQueueSource.start();
            JmsMessage message = kingHaraldTestQueueSource.createMessageBuilder()
                    .textMessage("fisk")
                    .userId("localhost")
                    .messageType(Constants.DATEX_2)
                    .publisherId("king_harald")
                    .publicationId("NO00001")
                    .publicationType("Obstruction")
                    .publisherName("publishername")
                    .protocolVersion("DATEX2;2.3")
                    .latitude(60.352374)
                    .longitude(13.334253)
                    .originatingCountry("SE")
                    .quadTreeTiles(",120002,")
                    .shardId(1)
                    .shardCount(1)
                    .timestamp(System.currentTimeMillis())
                    .build();
            kingHaraldTestQueueSource.sendNonPersistentMessage(message);
        }

        Thread.sleep(2000); // let the message expire on the queue with queue declaration "maximumMessageTtl": 1000

		CountDownLatch latch = new CountDownLatch(1);
		boolean success;
        try (Sink kingHaraldTestQueueSink = new Sink(Url, "expiry-queue", kingHaraldSSlContext, m -> latch.countDown())) {
			kingHaraldTestQueueSink.start();
			success = latch.await(1,TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
		assertThat(success).isFalse();
	}

	@Test
	public void sourceCloseIsClosed() throws JMSException, NamingException {
		Source source = new Source(Url, "test-queue", kingHaraldSSlContext);
		source.start();
		assertThat(source.isConnected()).isTrue();
		source.close();
		assertThat(source.isConnected()).isFalse();
	}

	@Test
	public void sendNonPersistentDenmByteMessage() throws JMSException, NamingException {
        try (Source source = new Source(Url, "test-queue", kingHaraldSSlContext)) {
            source.start();
            byte[] bytemessage = "FIIIIIISK!".getBytes(StandardCharsets.UTF_8);
            source.sendNonPersistentMessage(source.createMessageBuilder()
                    .bytesMessage(bytemessage)
                    .userId("localhost")
                    .messageType("DENM")
                    .publisherId("NO-12345")
                    .publicationId("pub-1")
                    .protocolVersion("DENM:1.2.2")
                    .originatingCountry("NO")
                    .quadTreeTiles("0122")
                    .serviceType("some-denm-service-type")
                    .causeCode(3)
                    .subCauseCode(6)
                    .timestamp(System.currentTimeMillis())
                    .build());
        }

		CountDownLatch latch = new CountDownLatch(1);
		boolean hasCountedDown;
        try (Sink sink = new Sink(Url, "test-queue", kingHaraldSSlContext, m -> latch.countDown())) {
			sink.start();
			hasCountedDown = latch.await(1, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertThat(hasCountedDown).isTrue();
	}

	@Test
	public void sendNonPersistentIviByteMessage() throws JMSException, NamingException {
        try (Source source = new Source(Url, "test-queue", kingHaraldSSlContext)) {
            source.start();

            byte[] bytemessage = "FIIIIIISK!".getBytes(StandardCharsets.UTF_8);
            JmsMessage message = source.createMessageBuilder()
                    .bytesMessage(bytemessage)
                    .userId("localhost")
                    .messageType("IVIM")
                    .publisherId("NO-12345")
                    .publicationId("pub-1")
                    .protocolVersion("IVI:1.2")
                    .originatingCountry("NO")
                    .quadTreeTiles("0122")
                    .serviceType("some-ivi-service-type")
                    .timestamp(System.currentTimeMillis())
                    .iviType("128")
                    .pictogramCategoryCode("557")
                    .build();

            source.sendNonPersistentMessage(message);
        }

		CountDownLatch latch = new CountDownLatch(1);
		boolean await;
		try (Sink sink = new Sink(Url, "test-queue", kingHaraldSSlContext,m -> latch.countDown())) {
			sink.start();
            await = latch.await(1, TimeUnit.SECONDS);
        } catch (Exception e) {
			throw new RuntimeException(e);
		}
		assertThat(await).isTrue();
	}


	@Test
	public void sendNonPersistentBytesMessageWithImage() throws JMSException, NamingException, IOException {
        try (ImageSource source = new ImageSource(Url, "test-queue", kingHaraldSSlContext)) {
            source.start();
            source.sendNonPersistentByteMessageWithImage("NO", "", "src/images/cabin_view.jpg");
        }

        CountDownLatch latch = new CountDownLatch(1);
		boolean await;
		try (Sink sink = new Sink(Url, "test-queue", kingHaraldSSlContext, m -> latch.countDown())) {
			sink.start();
            await = latch.await(1, TimeUnit.SECONDS);
		} catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertThat(await).isTrue();
	}

	@Test
    public void dynamicFilterMatchesOnlyOneMessageAndNotTheOther() throws Exception{
        AtomicInteger numMessages = new AtomicInteger();

        try (Sink sink = new Sink(Url, "test-queue",
                kingHaraldSSlContext,
                text -> numMessages.incrementAndGet(),
                "originatingCountry='NO' and causeCode = 6"
        )) {
            sink.start();
            try (Source source = new Source(Url, "test-queue", kingHaraldSSlContext)) {
                source.start();
                String messageText = "This is my DENM message :) ";
                source.sendNonPersistentMessage(source.createMessageBuilder()
                        .textMessage(messageText)
                        .userId("")
                        .publisherId("NO-123")
                        .publicationId("pub-1")
                        .messageType(Constants.DENM)
                        .causeCode(6)
                        .subCauseCode(61)
                        .originatingCountry("NO")
                        .protocolVersion("DENM:1.2.2")
                        .quadTreeTiles(",12003,")
                        .shardId(1)
                        .shardCount(1)
                        .timestamp(System.currentTimeMillis())
                        .build());
                source.sendNonPersistentMessage(source.createMessageBuilder()
                        .textMessage(messageText)
                        .publisherId("SE-234")
                        .publicationId("1")
                        .messageType(Constants.DENM)
                        .causeCode(6)
                        .subCauseCode(61)
                        .originatingCountry("SE")
                        .protocolVersion("DENM:1.2.2")
                        .quadTreeTiles(",13003")
                        .build());
            }
        }
        assertThat(numMessages.get()).isEqualTo(1);
    }

    @Test
    public void dynamicFilterDoesNotMatchAnyMessage() throws Exception{
        AtomicInteger numMessages = new AtomicInteger();

        try (Sink sink = new Sink(Url, "test-queue",
                kingHaraldSSlContext,
                text -> numMessages.incrementAndGet(),
                "originatingCountry='NO' and messageType = 'IVIM'"
        )) {
            sink.start();
            try (Source source = new Source(Url, "test-queue", kingHaraldSSlContext)) {
                source.start();
                String messageText = "This is my DENM message :) ";
                source.sendNonPersistentMessage(source.createMessageBuilder()
                        .textMessage(messageText)
                        .userId("")
                        .publisherId("NO-123")
                        .publicationId("pub-1")
                        .messageType(Constants.DENM)
                        .causeCode(6)
                        .subCauseCode(61)
                        .originatingCountry("NO")
                        .protocolVersion("DENM:1.2.2")
                        .quadTreeTiles(",12003,")
                        .shardId(1)
                        .shardCount(1)
                        .timestamp(System.currentTimeMillis())
                        .build());
            }
        }
        assertThat(numMessages.get()).isEqualTo(0);
    }

}
