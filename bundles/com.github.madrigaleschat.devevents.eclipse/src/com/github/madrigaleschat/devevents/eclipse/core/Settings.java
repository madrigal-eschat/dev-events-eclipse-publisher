package com.github.madrigaleschat.devevents.eclipse.core;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Publisher settings. The broker password is not part of this record; it lives in Eclipse secure
 * storage and is read only when connecting.
 *
 * @param brokerUrl MQTT broker URL without credentials
 * @param username MQTT username, blank for anonymous
 * @param clientId stable MQTT client ID
 * @param topicPrefix prefix of the MQTT topic
 * @param includeHost append the host label to the topic
 * @param hostLabel host label override; blank uses the machine host name
 * @param homeSubnet IPv4 CIDR gate; blank publishes on any network
 * @param includeProject include the project as the event subject
 * @param publishAutoBuilds publish task events for automatic workspace builds
 * @param eventModes per-event modes; missing entries are OFF
 */
public record Settings(
    String brokerUrl,
    String username,
    String clientId,
    String topicPrefix,
    boolean includeHost,
    String hostLabel,
    String homeSubnet,
    boolean includeProject,
    boolean publishAutoBuilds,
    Map<EventType, EventMode> eventModes) {

  private static final Set<String> SCHEMES = Set.of("tcp", "ssl", "ws", "wss");

  /** Copies the mode map so the record is immutable, filling missing events with OFF. */
  public Settings {
    EnumMap<EventType, EventMode> copy = new EnumMap<>(EventType.class);
    for (EventType type : EventType.values()) {
      copy.put(type, EventMode.OFF);
    }
    copy.putAll(eventModes);
    eventModes = Collections.unmodifiableMap(copy);
  }

  /** Default settings: every event OFF. */
  public static Settings defaults(String clientId) {
    return new Settings(
        "tcp://localhost:1883",
        "",
        clientId,
        "dev-events",
        true,
        "",
        "",
        true,
        false,
        new EnumMap<>(EventType.class));
  }

  /** The mode of an event; OFF when not configured. */
  public EventMode mode(EventType type) {
    return eventModes.getOrDefault(type, EventMode.OFF);
  }

  /** A copy with one event's mode changed. */
  public Settings withEventMode(EventType type, EventMode mode) {
    EnumMap<EventType, EventMode> modes = new EnumMap<>(EventType.class);
    modes.putAll(eventModes);
    modes.put(type, mode);
    return new Settings(
        brokerUrl,
        username,
        clientId,
        topicPrefix,
        includeHost,
        hostLabel,
        homeSubnet,
        includeProject,
        publishAutoBuilds,
        modes);
  }

  /** True when no event would be published. */
  public boolean allEventsOff() {
    for (EventType type : EventType.values()) {
      if (mode(type) != EventMode.OFF) {
        return false;
      }
    }
    return true;
  }

  /** Validates a broker URL, returning an error message when it is unusable. */
  public static Optional<String> validateBrokerUrl(String value) {
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      return Optional.of("Broker URL is not a valid URL");
    }
    if (uri.getScheme() == null || !SCHEMES.contains(uri.getScheme())) {
      return Optional.of("Broker URL scheme must be tcp, ssl, ws or wss");
    }
    if (uri.getRawUserInfo() != null) {
      return Optional.of("Broker URL must not contain a username or password");
    }
    if (uri.getHost() == null || uri.getHost().isEmpty()) {
      return Optional.of("Broker URL must include a hostname");
    }
    return Optional.empty();
  }
}
