package com.github.madrigaleschat.devevents.eclipse.mqtt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.jupiter.api.Test;

/**
 * Publishes through the real Paho transport to a throwaway loopback Mosquitto. Runs only when the
 * {@code MQTT_INTEGRATION_URL} environment variable is set, which {@code
 * scripts/integration-test.sh} and CI do.
 */
class MqttIntegrationTest {

  @Test
  void deliversAStructuredCloudEvent() throws Exception {
    String url = System.getenv().getOrDefault("MQTT_INTEGRATION_URL", "");
    assumeTrue(!url.isBlank(), "MQTT_INTEGRATION_URL is not set");
    String prefix = "dev-events-it-" + UUID.randomUUID();
    BlockingQueue<String> received = new LinkedBlockingQueue<>();
    BlockingQueue<String> topics = new LinkedBlockingQueue<>();

    MqttClient subscriber =
        new MqttClient(url, "it-sub-" + UUID.randomUUID(), new MemoryPersistence());
    subscriber.connect();
    subscriber.subscribe(
        prefix + "/#",
        0,
        (topic, message) -> {
          topics.add(topic);
          received.add(new String(message.getPayload(), StandardCharsets.UTF_8));
        });

    ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    PahoTransport transport = new PahoTransport(code -> {}, scheduler, 500L);
    Settings settings =
        new Settings(
                url,
                "",
                "it-pub-" + UUID.randomUUID(),
                prefix,
                true,
                "it-host",
                "",
                true,
                false,
                Map.of())
            .withEventMode(EventType.FILE_SAVED, EventMode.FULL);
    try {
      transport.connect(settings, new char[0]);
      long deadline = System.currentTimeMillis() + 10_000;
      while (!transport.isConnected() && System.currentTimeMillis() < deadline) {
        Thread.sleep(20);
      }
      assertTrue(transport.isConnected(), "transport connected");

      EventPublisher publisher =
          new EventPublisher(
              () -> settings,
              transport,
              () -> "ignored",
              "eclipse-java",
              List::of,
              Clock.systemUTC(),
              () -> "it-id",
              Path.of("/home/it"),
              code -> {});
      assertTrue(
          publisher.publish(
              EventType.FILE_SAVED,
              mode -> Payloads.file(mode, "src/Main.java"),
              Optional.of(Path.of("/home/it/projects/app"))));

      String json = received.poll(10, TimeUnit.SECONDS);
      assertEquals(prefix + "/it-host", topics.poll());
      assertTrue(json.startsWith("{\"specversion\":\"1.0\",\"id\":\"it-id\""), json);
      assertTrue(json.contains("\"type\":\"devevents.file.saved\""), json);
      assertTrue(json.contains("\"source\":\"editor/it-host/eclipse/eclipse-java\""), json);
      assertTrue(json.contains("\"sourcetype\":\"editor\""), json);
      assertTrue(json.contains("\"subject\":\"~/projects/app\""), json);
      assertTrue(json.contains("\"data\":{\"file_path\":\"src/Main.java\"}"), json);
    } finally {
      transport.close();
      scheduler.shutdownNow();
      subscriber.disconnect();
      subscriber.close();
    }
  }
}
