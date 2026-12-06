package com.github.madrigaleschat.devevents.eclipse.core;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A dev-events CloudEvents 1.0 envelope in structured content mode.
 *
 * @param id unique event ID
 * @param type event type
 * @param source {@code editor/{host}/eclipse/{specific}}
 * @param subject project, relative to the home directory; omitted when empty
 * @param time publisher-side time the event fired
 * @param data event payload
 */
public record CloudEvent(
    String id,
    EventType type,
    String source,
    Optional<String> subject,
    Instant time,
    Map<String, Object> data) {

  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  /** Serialises the envelope with attributes in the order the protocol lists them. */
  public String toJson() {
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("specversion", "1.0");
    envelope.put("id", id);
    envelope.put("type", type.wireName());
    envelope.put("source", source);
    envelope.put("sourcetype", "editor");
    subject.filter(s -> !s.isEmpty()).ifPresent(s -> envelope.put("subject", s));
    envelope.put("time", TIME_FORMAT.format(time));
    envelope.put("data", data);
    return Json.write(envelope);
  }
}
