package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventPublisherTest {

  private static final class FakeTransport implements EventPublisher.Transport {
    boolean connected = true;
    RuntimeException failure;
    final List<String> topics = new ArrayList<>();
    final List<String> payloads = new ArrayList<>();

    @Override
    public boolean isConnected() {
      return connected;
    }

    @Override
    public void publish(String topic, byte[] payload) {
      if (failure != null) {
        throw failure;
      }
      topics.add(topic);
      payloads.add(new String(payload, StandardCharsets.UTF_8));
    }
  }

  private final FakeTransport transport = new FakeTransport();
  private final AtomicReference<Settings> settings = new AtomicReference<>();
  private final List<Inet4Address> addresses = new ArrayList<>();
  private final List<String> diagnostics = new ArrayList<>();
  private EventPublisher publisher;

  @BeforeEach
  void setUp() throws Exception {
    settings.set(
        Settings.defaults("c")
            .withEventMode(EventType.FILE_SAVED, EventMode.FULL)
            .withEventMode(EventType.VCS_COMMITTED, EventMode.REDACTED));
    addresses.add((Inet4Address) InetAddress.getByName("192.168.1.5"));
    publisher =
        new EventPublisher(
            settings::get,
            transport,
            () -> "jeff.local",
            "eclipse-java",
            () -> addresses,
            Clock.fixed(Instant.parse("2026-06-29T11:00:00Z"), ZoneOffset.UTC),
            () -> "id-1",
            Path.of("/home/jeff"),
            diagnostics::add);
  }

  @Test
  void publishesAStructuredCloudEventToTheHostTopic() {
    boolean sent =
        publisher.publish(
            EventType.FILE_SAVED,
            mode -> Payloads.file(mode, "src/A.java"),
            Optional.of(Path.of("/home/jeff/projects/app")));

    assertTrue(sent);
    assertEquals(List.of("dev-events/jeff"), transport.topics);
    assertEquals(
        "{\"specversion\":\"1.0\",\"id\":\"id-1\",\"type\":\"devevents.file.saved\","
            + "\"source\":\"editor/jeff/eclipse/eclipse-java\",\"sourcetype\":\"editor\","
            + "\"subject\":\"~/projects/app\",\"time\":\"2026-06-29T11:00:00.000Z\","
            + "\"data\":{\"file_path\":\"src/A.java\"}}",
        transport.payloads.get(0));
  }

  @Test
  void skipsEventsThatAreOff() {
    boolean sent = publisher.publish(EventType.KEYPRESSES, mode -> Map.of(), Optional.empty());

    assertEquals(false, sent);
    assertEquals(List.of(), transport.payloads);
  }

  @Test
  void nonRedactableEventsTreatRedactedAsFull() {
    List<EventMode> seen = new ArrayList<>();
    publisher.publish(
        EventType.VCS_COMMITTED,
        mode -> {
          seen.add(mode);
          return Map.of();
        },
        Optional.empty());

    assertEquals(List.of(EventMode.FULL), seen);
  }

  @Test
  void omitsSubjectWhenProjectsAreExcluded() {
    settings.set(
        new Settings(
            "tcp://h:1883",
            "",
            "c",
            "events",
            false,
            "Desk",
            "",
            false,
            false,
            settings.get().eventModes()));

    publisher.publish(
        EventType.FILE_SAVED, Payloads::empty, Optional.of(Path.of("/home/jeff/projects/app")));

    assertEquals(List.of("events"), transport.topics);
    assertEquals(false, transport.payloads.get(0).contains("subject"));
    assertTrue(
        transport.payloads.get(0).contains("\"source\":\"editor/desk/eclipse/eclipse-java\""));
  }

  @Test
  void skipsWhenOffTheHomeNetwork() {
    settings.set(
        new Settings(
            "tcp://h:1883",
            "",
            "c",
            "dev-events",
            true,
            "",
            "10.0.0.0/8",
            true,
            false,
            settings.get().eventModes()));

    assertEquals(false, publisher.publish(EventType.FILE_SAVED, Payloads::empty, Optional.empty()));
    assertEquals(List.of(), transport.payloads);
  }

  @Test
  void skipsWhenDisconnected() {
    transport.connected = false;

    assertEquals(false, publisher.publish(EventType.FILE_SAVED, Payloads::empty, Optional.empty()));
    assertEquals(List.of(), transport.payloads);
  }

  @Test
  void swallowsTransportFailuresAndRecordsADiagnosticCode() {
    transport.failure = new IllegalStateException("secret detail");

    assertEquals(false, publisher.publish(EventType.FILE_SAVED, Payloads::empty, Optional.empty()));
    assertEquals(List.of("publish_failed: IllegalStateException"), diagnostics);
  }

  @Test
  void reportsWhetherAnEventIsEnabled() {
    assertTrue(publisher.isEnabled(EventType.FILE_SAVED));
    assertEquals(false, publisher.isEnabled(EventType.KEYPRESSES));
  }
}
