package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CloudEventTest {

  private static final Instant TIME = Instant.parse("2026-06-29T11:00:00Z");

  @Test
  void serialisesTheStructuredEnvelopeInSpecOrder() {
    CloudEvent event =
        new CloudEvent(
            "550e8400-e29b-41d4-a716-446655440000",
            EventType.FILE_SAVED,
            "editor/jeff/eclipse/eclipse-java",
            Optional.of("~/projects/my-project"),
            TIME,
            Map.of("file_path", "src/Main.java"));

    assertEquals(
        "{\"specversion\":\"1.0\",\"id\":\"550e8400-e29b-41d4-a716-446655440000\","
            + "\"type\":\"devevents.file.saved\",\"source\":\"editor/jeff/eclipse/eclipse-java\","
            + "\"sourcetype\":\"editor\",\"subject\":\"~/projects/my-project\","
            + "\"time\":\"2026-06-29T11:00:00.000Z\",\"data\":{\"file_path\":\"src/Main.java\"}}",
        event.toJson());
  }

  @Test
  void omitsSubjectWhenAbsentOrEmpty() {
    CloudEvent absent =
        new CloudEvent("1", EventType.VCS_COMMITTED, "editor/h", Optional.empty(), TIME, Map.of());
    CloudEvent empty =
        new CloudEvent("1", EventType.VCS_COMMITTED, "editor/h", Optional.of(""), TIME, Map.of());

    String expected =
        "{\"specversion\":\"1.0\",\"id\":\"1\",\"type\":\"devevents.vcs.committed\","
            + "\"source\":\"editor/h\",\"sourcetype\":\"editor\","
            + "\"time\":\"2026-06-29T11:00:00.000Z\",\"data\":{}}";
    assertEquals(expected, absent.toJson());
    assertEquals(expected, empty.toJson());
  }

  @Test
  void keepsMillisecondPrecision() {
    CloudEvent event =
        new CloudEvent(
            "1",
            EventType.KEYPRESSES,
            "editor/h",
            Optional.empty(),
            Instant.parse("2026-06-29T11:00:00.123456Z"),
            Map.of("count", 1));

    assertEquals(true, event.toJson().contains("\"time\":\"2026-06-29T11:00:00.123Z\""));
  }
}
